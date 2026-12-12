package com.deviceagent.tools;
import android.os.Looper;
import com.deviceagent.shell.*;
import com.deviceagent.daemon.SystemContext;
import java.util.*;

/** On-device acceptance through the rebuilt public tool boundary. */
public final class HarnessDeviceCheck {
 private static int checks=0;
 private static void check(boolean value,String label){if(!value)throw new AssertionError(label);checks++;System.out.println("PASS "+label);}
 private static Map<String,Object> invoke(AndroidTools tools,String name,Map<String,Object> input,String session){var args=new LinkedHashMap<>(input);if(session!=null)args.put("sessionId",session);if(!Set.of("android.observe","android.wait","android.task_inspect","android.packages","android.logs","android.devices").contains(name))args.put("requestId",UUID.randomUUID().toString());var result=tools.call(name,args);if(!"succeeded".equals(result.get("outcome")))System.out.println("RECEIPT "+name+" "+result.get("code"));return result;}
 private static Map<String,Object> exists(String label){return Map.of("kind","exists","selector",Map.of("label",label));}
 @SuppressWarnings("unchecked") private static String target(Map<String,Object> view,String label){return (String)((List<Map<String,Object>>)view.get("controls")).stream().filter(c->label.equalsIgnoreCase((String)c.get("label"))).findFirst().orElseThrow().get("id");}
 @SuppressWarnings("unchecked") private static String controlLabel(Map<String,Object> view,String label){return (String)((List<Map<String,Object>>)view.get("controls")).stream().filter(c->label.equalsIgnoreCase((String)c.get("label"))).findFirst().orElseThrow().get("label");}
 public static void main(String[] args){
        DeviceCheckGuard.start("HarnessDeviceCheck");
  VirtualDisplayHost display=null;AndroidTools tools=null;String session=null;int exit=1;String fixture=args.length>0?args[0]:"com.androidbackstage.app";
  try{
   if(Looper.myLooper()==null)Looper.prepareMainLooper();var context=SystemContext.create(fixture);display=new VirtualDisplayHost(context);
   tools=new AndroidTools(new LocalExecutor(display,new AccessibilityHost(),new InteractionHost(context)),fixture,"/data/local/tmp/backstage-harness-check/config.json");
   var begun=invoke(tools,"android.task_begin",Map.of("leaseMinutes",2),null);
   if("screen_off_blocked".equals(begun.get("code"))&&Arrays.asList(args).contains("--private-screen-off")){
    check(Boolean.FALSE.equals(begun.get("inputDelivered"))&&!begun.containsKey("sessionId"),"screen-off protection rejects the session by default");
    // This isolated fixture has no daemon config. Test the second policy in memory only.
    tools.setAllowScreenOff(true);
    begun=invoke(tools,"android.task_begin",Map.of("leaseMinutes",2),null);
   }
   session=(String)begun.get("sessionId");check("succeeded".equals(begun.get("outcome"))&&session!=null,"session creates a private display");
   var opened=invoke(tools,"android.open",Map.of("package",fixture,"activity","com.deviceagent.app.EvidenceTestActivity","verify",exists("Ready"),"timeoutMs",10000),session);check("succeeded".equals(opened.get("outcome")),"open activity and generic readiness");
   var first=invoke(tools,"android.observe",Map.of("full",true),session);check(first.containsKey("observation")&&first.containsKey("controls")&&!first.containsKey("ui")&&!first.containsKey("ok")&&!first.containsKey("elapsedMs"),"compact canonical observation");
   String checkLabel=controlLabel(first,"Check action"),selectLabel=controlLabel(first,"Select middle");
   String button=target(first,"Check action");
   var clicked=invoke(tools,"android.tap",Map.of("observation",first.get("observation"),"target",button,"verify",exists("Action observed")),session);check("succeeded".equals(clicked.get("outcome"))&&Boolean.TRUE.equals(clicked.get("inputDelivered")),"native target click and verification");
   var stable=invoke(tools,"android.tap",Map.of("observation",first.get("observation"),"target",button),session);check("succeeded".equals(stable.get("outcome")),"target survives unrelated status change");
   var miss=invoke(tools,"android.tap",Map.of("selector",Map.of("label","Does not exist")),session);check("target_not_found".equals(miss.get("code"))&&Boolean.FALSE.equals(miss.get("inputDelivered")),"missing selector sends no input");
   var invalid=invoke(tools,"android.open",Map.of("url","javascript:alert(1)"),session);check("invalid_argument".equals(invalid.get("code"))&&Boolean.FALSE.equals(invalid.get("inputDelivered")),"unsupported URL sends no input");
   String unicode="café 日本語 🙂 e\u0301";
   var typed=invoke(tools,"android.type",Map.of("selector",Map.of("label","Test text"),"text",unicode),session);check("succeeded".equals(typed.get("outcome"))&&Boolean.TRUE.equals(PrimitiveArguments.map(typed.get("verification")).get("matched")),"targeted Unicode replacement and value verification");
   var selected=invoke(tools,"android.tap",Map.of("selector",Map.of("label",selectLabel),"verify",Map.of("all",List.of(Map.of("kind","field","selector",Map.of("label","Test text"),"value","left OLD right"),Map.of("kind","stable","selectors",List.of(Map.of("label","Test text")),"durationMs",500)))),session);
   check("succeeded".equals(selected.get("outcome")),"selected field is ready for insertion");
   var inserted=invoke(tools,"android.type",Map.of("selector",Map.of("label","Test text"),"text","日本語","mode","insert","verify",Map.of("kind","field","selector",Map.of("label","Test text"),"value","left 日本語 right")),session);check("succeeded".equals(inserted.get("outcome")),"insertion preserves selection surroundings");
   var sequence=invoke(tools,"android.sequence",Map.of("steps",List.of(Map.of("tool","android.type","arguments",Map.of("selector",Map.of("label","Test text"),"text","sequence")),Map.of("tool","android.tap","arguments",Map.of("selector",Map.of("label",checkLabel),"verify",exists("Action observed"))))),session);check("succeeded".equals(sequence.get("outcome"))&&sequence.get("completedSteps").equals(2),"sequence uses the same type and tap primitives");
   var stopped=invoke(tools,"android.sequence",Map.of("steps",List.of(Map.of("tool","android.tap","arguments",Map.of("selector",Map.of("label",checkLabel),"verify",exists("Missing"),"timeoutMs",0)),Map.of("tool","android.type","arguments",Map.of("selector",Map.of("label","Test text"),"text","wrong")))),session);check("failed".equals(stopped.get("outcome"))&&stopped.get("completedSteps").equals(0)&&Boolean.TRUE.equals(stopped.get("inputDelivered")),"sequence stops after failed verification with delivery retained");
   var unchanged=invoke(tools,"android.observe",Map.of("verify",Map.of("kind","field","selector",Map.of("label","Test text"),"value","sequence"),"timeoutMs",0),session);check("succeeded".equals(unchanged.get("outcome")),"later sequence write did not run");
   var ownership=tools.callOwned("android.observe",Map.of("sessionId",session),"other");check("session_not_owned".equals(ownership.get("code")),"foreign session is rejected");
   var debug=invoke(tools,"android.observe",Map.of("detail","debug","image","always","scale",0.5),session);check(debug.containsKey("ui")&&debug.get("image") instanceof Map,"debug tree and unified image capture");
   var image=PrimitiveArguments.map(debug.get("image"));check(image.containsKey("screenshotId")&&image.containsKey("scaleX")&&image.containsKey("sourceWidth"),"capture metadata and coordinate mapping");
   java.nio.file.Files.write(java.nio.file.Paths.get("/data/local/tmp/backstage-harness-check.png"),Base64.getDecoder().decode((String)image.get("pngBase64")));
   var inspected=invoke(tools,"android.task_inspect",Map.of(),session);check(inspected.containsKey("activityTasks")&&inspected.containsKey("leaseExpiresAt"),"session inspection includes activity tasks and lease");
   var rows=(List<?>)inspected.get("activityTasks");var task=rows.stream().map(PrimitiveArguments::map).filter(t->fixture.equals(t.get("package"))).findFirst().orElseThrow();
   var reopened=invoke(tools,"android.open",Map.of("activityTaskId",task.get("activityTaskId"),"verify",exists("Action observed"),"timeoutMs",5000),session);
   check("succeeded".equals(reopened.get("outcome"))&&"ready".equals(reopened.get("readiness"))&&Boolean.TRUE.equals(reopened.get("launchAccepted")),"exact owned activity reopens with verified readiness");
   var foreign=invoke(tools,"android.open",Map.of("activityTaskId",2147483647),session);check(Boolean.FALSE.equals(foreign.get("inputDelivered"))&&"task_not_owned".equals(foreign.get("code")),"foreign activity cannot reopen");
   var unverified=invoke(tools,"android.open",Map.of("activityTaskId",task.get("activityTaskId")),session);check("unverified".equals(unverified.get("readiness"))&&Boolean.TRUE.equals(unverified.get("launchAccepted")),"launch acceptance does not claim readiness");
   var recording=invoke(tools,"android.record",Map.of("operation","start","fps",5,"maxSeconds",4),session);
   check("succeeded".equals(recording.get("outcome"))&&recording.containsKey("path"),"private recording starts");
   String clipPath=(String)recording.get("path");
   Thread.sleep(1600);
    var clip=invoke(tools,"android.record",Map.of("operation","stop"),session);
    check("stopped".equals(clip.get("state"))&&((Number)clip.get("frames")).intValue()>0,"recording stops with frames");
    var pull=Map.<String,Object>of("operation","pull","path",clipPath,"offset",0,"length",1024);
    var foreignClip=tools.callOwned("android.file",pull,"other");
    check("session_not_owned".equals(foreignClip.get("code"))&&!foreignClip.containsKey("dataBase64"),"other assistants cannot read recordings");
    var chunk=tools.call("android.file",pull);
    check("succeeded".equals(chunk.get("outcome")),"recording can be pulled through the file tool");
    var bytes=Base64.getDecoder().decode((String)chunk.get("dataBase64"));
    check(bytes.length>12&&new String(bytes,4,4,java.nio.charset.StandardCharsets.US_ASCII).equals("ftyp"),"recording writes an MP4 container");

   var prepared=invoke(tools,"android.tap",Map.of("selector",Map.of("label","Prepare inbox file"),"verify",exists("File ready")),session);
   check("succeeded".equals(prepared.get("outcome")),"private fixture prepares an inbox attachment");
   if("com.androidbackstage.launchcheck".equals(fixture)){
    // Read only the isolated fixture's pipe. Never execute or print the script.
    String read="content read --uri content://com.androidbackstage.launchcheck.startup/start";
    var firstRead=LocalShell.run(read,null,5000);
    check(firstRead.getInt("exit")==0&&firstRead.getByteArray("stdout").length>500,"private USB start is available once");
    var secondRead=LocalShell.run(read,null,5000);
    check(secondRead.getByteArray("stdout").length==0,"USB start refuses a second read");
   }
   String attachment="content://"+fixture+".shares/inbox/0123456789abcdef0123456789abcdef/test.txt";
   tools.inbox().clear(); // Only the isolated harness directory.
   var item=tools.inbox().add("fixture",null,"text/plain",fixture,List.of(Map.of("path",attachment,"name","test.txt")));
   var readFile=Map.<String,Object>of("operation","pull","path",attachment,"offset",0,"length",1048576);
   var inboxFile=tools.call("android.file",readFile);
   check(Integer.valueOf(240*1024).equals(inboxFile.get("bytes"))||Long.valueOf(240*1024).equals(inboxFile.get("bytes")),"a large shared file returns a bounded first chunk");
   var lastChunk=tools.call("android.file",Map.of("operation","pull","path",attachment,"offset",inboxFile.get("nextOffset"),"fileId",inboxFile.get("fileId")));
   check("cHJpdmF0ZSBmaXh0dXJl".equals(lastChunk.get("dataBase64"))&&Boolean.TRUE.equals(lastChunk.get("eof")),"the file tool reads the final shared bytes");
   var remove=tools.call("android.personal",Map.of("operation","inbox","itemId",item.get("itemId"),"requestId",UUID.randomUUID().toString()));
   check(Boolean.TRUE.equals(remove.get("removed")),"the assistant removes the shared item");
   check("file_unavailable".equals(tools.call("android.file",readFile).get("code")),"removing the item also revokes file access");

   tools.privacyFence().set(List.of(fixture));
   var blocked=invoke(tools,"android.observe",Map.of("image","always"),session);
   check("blocked_app".equals(blocked.get("code"))&&!blocked.containsKey("image")&&!blocked.containsKey("controls"),"blocking the open fixture hides controls and pixels");
   var prevented=invoke(tools,"android.tap",Map.of("x",80,"y",125),session);
   check("blocked_app".equals(prevented.get("code"))&&Boolean.FALSE.equals(prevented.get("inputDelivered")),"blocked fixture receives no tap");
   tools.privacyFence().set(List.of());
   var disabled=invoke(tools,"android.shell",Map.of("command","exit 7"),null);
   check("shell_disabled".equals(disabled.get("code"))&&Boolean.FALSE.equals(PrimitiveArguments.map(tools.status().get("capabilities")).get("shell")),"shell is off by default and reports unavailable");
   tools.setAllowShell(true);
   var shell=invoke(tools,"android.shell",Map.of("command","printf output; printf error >&2; exit 7"),null);check(shell.get("exitCode").equals(7)&&shell.get("stdout").equals("output")&&shell.get("stderr").equals("error"),"shell exit and streams preserved");
   tools.setAllowShell(false);
   if(Arrays.asList(args).contains("--location")){
    var cache=tools.call("android.location",Map.of("maxAgeMs",0,"timeoutMs",0));
    var cachedFix=PrimitiveArguments.map(cache.get("fix"));
    check(!"succeeded".equals(cache.get("outcome"))||((Number)cachedFix.get("ageMs")).longValue()==0,"cache-only location never accepts stale data");
    long locationStart=android.os.SystemClock.elapsedRealtime();
    var current=tools.call("android.location",Map.of("maxAgeMs",1000,"accuracyMeters",100));
    long locationElapsed=android.os.SystemClock.elapsedRealtime()-locationStart;
    var fix=PrimitiveArguments.map(current.get("fix"));
    System.out.println("LOCATION "+Json.stringify(Json.mapOf("outcome",current.get("outcome"),"elapsedMs",locationElapsed,"source",fix.get("source"),"provider",fix.get("provider"),"ageMs",fix.get("ageMs"),"accuracyMeters",fix.get("accuracyMeters"),"code",current.get("code"))));
    check(locationElapsed<22000,"location respects the request deadline");
    check("succeeded".equals(current.get("outcome"))&&((Number)fix.get("ageMs")).longValue()<=1000&&((Number)fix.get("accuracyMeters")).doubleValue()<=100,"fresh location meets requested limits");
   }
   var finished=invoke(tools,"android.task_finish",Map.of(),session);check("succeeded".equals(finished.get("outcome"))&&((List<?>)finished.get("released")).contains("display"),"finish releases owned display");
   check(!java.nio.file.Files.exists(java.nio.file.Paths.get(clipPath)),"finish removes the recording");
   var again=invoke(tools,"android.task_finish",Map.of(),session);check(((List<?>)again.get("released")).isEmpty(),"finish is idempotent");session=null;
   System.out.println("HARNESS CHECK COMPLETE "+checks);exit=0;
  }catch(Throwable e){e.printStackTrace(System.out);}
  finally{if(tools!=null&&session!=null)try{invoke(tools,"android.task_finish",Map.of(),session);}catch(Exception ignored){}if(display!=null)display.handle("stop",new android.os.Bundle());}
  System.exit(exit);
 }
}
