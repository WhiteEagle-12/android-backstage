package com.deviceagent.tools;

import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.*;

/** Bounded file reads with a version check before and after each chunk. */
public final class FileChunks {
    public static final int MAX_BYTES=1024*1024;
    private FileChunks(){}
    /** Block access to Backstage daemon state, private app data, and ADB keys (including via symlinks or .. traversal). */
    public static void requireSafePath(String rawPath){
        if(rawPath==null||rawPath.isBlank())throw new IllegalArgumentException("Use a valid file path");
        Path p;
        try{p=Paths.get(rawPath);}catch(InvalidPathException e){throw new IllegalArgumentException("Use a valid file path");}
        Path normalized=p.toAbsolutePath().normalize();
        checkBlockedNormalized(normalized.toString());
        try{
            Path real=Files.exists(normalized)?normalized.toRealPath():resolveParentReal(normalized);
            checkBlockedNormalized(real.toString());
        }catch(InputNotSentException e){throw e;}
        catch(Exception ignored){}
    }
    private static Path resolveParentReal(Path normalized)throws Exception{
        Path cur=normalized;
        Deque<Path> tail=new ArrayDeque<>();
        while(cur!=null&&!Files.exists(cur)){
            if(cur.getFileName()!=null)tail.addFirst(cur.getFileName());
            cur=cur.getParent();
        }
        Path base=cur!=null?cur.toRealPath():normalized.getRoot();
        if(base==null)return normalized;
        for(Path seg:tail)base=base.resolve(seg);
        return base.normalize();
    }
    private static void checkBlockedNormalized(String pathStr){
        String p=pathStr.replace('\\','/');
        while(p.endsWith("/")&&p.length()>1)p=p.substring(0,p.length()-1);
        if(p.equals("/data/local/tmp/backstage")||p.startsWith("/data/local/tmp/backstage/")
                ||p.equals("/data/misc/adb")||p.startsWith("/data/misc/adb/")
                ||p.equals("/data/data/com.androidbackstage.app")||p.startsWith("/data/data/com.androidbackstage.app/")
                ||p.matches("^/data/user/[^/]+/com\\.androidbackstage\\.app(/.*)?$")
                ||p.matches("^/data/user_de/[^/]+/com\\.androidbackstage\\.app(/.*)?$")
                ||p.equals("/sdcard/Android/data/com.androidbackstage.app")||p.startsWith("/sdcard/Android/data/com.androidbackstage.app/")
                ||p.matches("^/storage/emulated/[^/]+/Android/data/com\\.androidbackstage\\.app(/.*)?$")){
            throw fail("path_blocked","Access to Backstage internal files is blocked.");
        }
    }
    public static Map<String,Object> read(String name,Long offset,Integer length,String expected){
        return read(name,offset,length,expected,false);
    }
    static Map<String,Object> read(String name,Long offset,Integer length,String expected,boolean sessionRecording){
        long start=offset==null?0:offset;
        if(start<0||length!=null&&(length<1||length>MAX_BYTES))throw new IllegalArgumentException("Use a nonnegative offset and a length from 1 to 1048576 bytes");
        if(expected!=null&&!expected.matches("file_[a-f0-9]{64}"))throw new IllegalArgumentException("Use fileId from the first chunk");
        if(!sessionRecording)requireSafePath(name);
        try{
            ActionDeadline.check();Path path=Paths.get(name).toRealPath();
            if(sessionRecording){
                if(!path.equals(Paths.get(name)))throw fail("path_blocked","Use the original recording path.");
            }else checkBlockedNormalized(path.toString());
            var before=Files.readAttributes(path,BasicFileAttributes.class);
            if(!before.isRegularFile())throw fail("not_a_file","Choose a regular file to download.");
            String version=identity(path,before);
            try(var channel=FileChannel.open(path,StandardOpenOption.READ)){
                var result=chunk(channel,name,start,length,offset==null,expected,version,before.size());
                if(!version.equals(identity(path,Files.readAttributes(path,BasicFileAttributes.class))))throw changed();
                return result;
            }
        }catch(InputNotSentException e){throw e;}
        catch(InvalidPathException e){throw new IllegalArgumentException("Use a valid file path");}
        catch(Exception e){throw fail("file_unavailable","The file could not be read. Check its path and Android access permissions.");}
    }
    public static Map<String,Object> readInbox(FileChannel channel,String name,Map<String,Object> args)throws java.io.IOException{
        long start=args.get("offset") instanceof Number n?n.longValue():0L;
        // Leave room for Base64 and UTF-16 in the provider's Binder response.
        int length=Math.min(240*1024,Json.integer(args,"length",MAX_BYTES));
        if(start<0||length<1)throw new IllegalArgumentException("Use a valid file range.");
        String version="file_"+hash(name.getBytes(StandardCharsets.UTF_8));
        return chunk(channel,name,start,length,!args.containsKey("offset"),Json.string(args,"fileId"),version,channel.size());
    }
    private static Map<String,Object> chunk(FileChannel channel,String name,long start,Integer length,boolean implicit,String expected,String version,long size)throws java.io.IOException{
        if(expected!=null&&!expected.equals(version))throw changed();
        if(implicit&&length==null&&size>MAX_BYTES)throw fail("file_too_large","Start with offset 0. Use nextOffset and fileId for each subsequent chunk.");
        if(start>size)throw fail("invalid_file_offset","The offset is past the end of the file. Start at offset 0.");
        int count=(int)Math.min(length==null?MAX_BYTES:length,size-start);
        byte[] bytes=new byte[count];
        channel.position(start);var buffer=ByteBuffer.wrap(bytes);
        while(buffer.hasRemaining()){ActionDeadline.check();if(channel.read(buffer)<0)throw changed();}
        if(channel.size()!=size)throw changed();
        long next=start+count;
        return Json.mapOf("path",name,"bytes",count,"totalBytes",size,"offset",start,"nextOffset",next,"eof",next==size,"fileId",version,"sha256",hash(bytes),"dataBase64",Base64.getEncoder().encodeToString(bytes));
    }
    private static String identity(Path path,BasicFileAttributes attrs)throws Exception{
        Object changedAt;
        try{changedAt=Files.getAttribute(path,"unix:ctime");}catch(UnsupportedOperationException|IllegalArgumentException e){changedAt=attrs.lastModifiedTime();}
        return "file_"+hash((path+"\n"+attrs.fileKey()+"\n"+attrs.size()+"\n"+attrs.lastModifiedTime()+"\n"+changedAt).getBytes(StandardCharsets.UTF_8));
    }
    private static String hash(byte[] value){
        try{
            StringBuilder out=new StringBuilder();
            for(byte b:MessageDigest.getInstance("SHA-256").digest(value))out.append(String.format(Locale.ROOT,"%02x",b));
            return out.toString();
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static InputNotSentException fail(String code,String message){return new InputNotSentException(code,message);}
    private static InputNotSentException changed(){return fail("file_changed","The file changed during download. Start again from offset 0 to avoid combining different versions.");}
}
