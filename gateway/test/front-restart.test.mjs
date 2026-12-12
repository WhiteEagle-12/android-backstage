import test from 'node:test';
import assert from 'node:assert/strict';
import {spawn} from 'node:child_process';
import fs from 'node:fs';
import http from 'node:http';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';

const freePort=()=>new Promise(r=>{const s=net.createServer().listen(0,'127.0.0.1',()=>{const p=s.address().port;s.close(()=>r(p));});});
const post=(port,body)=>fetch(`http://127.0.0.1:${port}/work/mcp`,{method:'POST',headers:{'content-type':'application/json','x-forwarded-proto':'https'},body});

test('the front holds Work requests while Work restarts, and sends each one once',async t=>{
  const dir=fs.mkdtempSync(path.join(os.tmpdir(),'bs-front-'));t.after(()=>fs.rmSync(dir,{recursive:true,force:true}));
  const [front,relay,work]=await Promise.all([freePort(),freePort(),freePort()]);
  const child=spawn(process.execPath,[new URL('../front.mjs',import.meta.url).pathname],{env:{...process.env,PORT:String(front),BACKSTAGE_INTERNAL_RELAY_PORT:String(relay),BACKSTAGE_WORK_UPSTREAM_PORT:String(work),RELAY_DATA_DIR:dir},stdio:['ignore','pipe','inherit']});
  t.after(()=>child.kill());
  await new Promise(r=>child.stdout.on('data',d=>{if(/ready/.test(d))r();}));
  const seen=[];
  const start=()=>new Promise(r=>{const s=http.createServer((req,res)=>{let b='';req.on('data',c=>b+=c);req.on('end',()=>{seen.push(b);if(b==='drop-response')return res.destroy();res.end('ok:'+b);});}).listen(work,'127.0.0.1',()=>r(s));});
  // Work is down when the requests arrive and comes up 1.5 s later.
  const pending=[post(front,'{"a":1}'),post(front,'{"a":2}')];
  await new Promise(r=>setTimeout(r,1500));
  let server=await start();
  const replies=await Promise.all(pending);
  assert.deepEqual(await Promise.all(replies.map(r=>r.text())),['ok:{"a":1}','ok:{"a":2}']);
  // A restart while keep-alive sockets sit idle must not fail the next request.
  await new Promise(r=>{server.close(r);server.closeAllConnections();});
  server=await start();t.after(()=>server.close());
  assert.equal(await (await post(front,'{"a":3}')).text(),'ok:{"a":3}');
  // A reused socket that drops after dispatch provides no non-delivery proof.
  const lost=await post(front,'drop-response');
  assert.equal(lost.status,502);
  assert.equal(seen.filter(body=>body==='drop-response').length,1);
  assert.equal(await (await post(front,'{"a":4}')).text(),'ok:{"a":4}');
  assert.deepEqual(seen,['{"a":1}','{"a":2}','{"a":3}','drop-response','{"a":4}']);
});

test('cloud startup requires private pairing, a vault and temporary receipts',async t=>{
  const {randomBytes}=await import('node:crypto');
  const dir=fs.mkdtempSync(path.join(os.tmpdir(),'bs-cloud-'));
  t.after(()=>fs.rmSync(dir,{recursive:true,force:true}));
  const [front,relay,work]=await Promise.all([freePort(),freePort(),freePort()]);
  const internal='http://127.0.0.1:'+relay;
  const env={PATH:process.env.PATH,HOME:dir,HOST:'127.0.0.1',BACKSTAGE_CLOUD_MODE:'1',RELAY_DATA_DIR:path.join(dir,'relay'),
    BACKSTAGE_WORK_STATE:path.join(dir,'work'),BACKSTAGE_RELAY_URL:'https://relay.example',BACKSTAGE_RELAY_INTERNAL_URL:internal,
    BACKSTAGE_WORK_UPSTREAM_PORT:String(work),BACKSTAGE_INTERNAL_RELAY_PORT:String(relay),
    RELAY_INTERNAL_TOKEN:randomBytes(32).toString('hex'),BACKSTAGE_VAULT_KEY:randomBytes(32).toString('hex')};
  const start=async(name,overrides={})=>{
    const child=spawn(process.execPath,[new URL('../'+name+'.mjs',import.meta.url).pathname],{
      env:{...env,PORT:String(name==='front'?front:work),...overrides},stdio:['ignore','pipe','pipe']});
    t.after(()=>{if(child.exitCode===null)child.kill();});
    return new Promise(resolve=>{
      child.on('exit',()=>resolve('exit'));
      child.stdout.on('data',b=>{if(/ready on loopback|Work listening/.test(b))resolve('ready');});
    });
  };
  assert.equal(await start('server',{BACKSTAGE_VAULT_KEY:''}),'exit');
  assert.equal(await start('server',{BACKSTAGE_AUDIT_LOG:'1'}),'exit');
  assert.equal(await start('front',{RELAY_ZERO_RETENTION:'0'}),'exit');
  assert.equal(await start('front',{RELAY_ALLOW_PUBLIC_PAIR:'1'}),'exit');
  assert.equal(await start('server'),'ready');
  assert.equal(await start('front'),'ready');
  const external='http://127.0.0.1:'+front;
  assert.equal((await fetch(external+'/work/health')).status,200);
  const pair=async(base,headers)=>fetch(base+'/v1/pair/connect',{method:'POST',headers,body:'{}'});
  const headers={'x-backstage-internal-key':env.RELAY_INTERNAL_TOKEN,'x-backstage-owner':'fixture'};
  assert.equal((await pair(external,headers)).status,403);
  assert.equal((await pair(internal,headers)).status,200);
  assert.equal((await fetch(external+'/work/internal/admin/owners',{headers})).status,404);
});
