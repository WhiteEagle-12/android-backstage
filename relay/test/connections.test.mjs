import test from 'node:test';
import assert from 'node:assert/strict';
import {withRelay,httpJson,deviceHeaders,apiHeaders,pairSession,fakeEnvelope} from './helpers.mjs';
import {beginConnection} from '../../cli/connect.mjs';
import {Spake2,ALICE_NAME,BOB_NAME} from '../../cli/spake2.mjs';
import {linkKey,confirmB,confirmA,b64url,unb64url} from '../../cli/crypto.mjs';

import {approve} from './connection-helper.mjs';

test('keyless setup proves phone possession and isolates two phones and sibling connections',()=>withRelay(async({url,apiKey})=>{
  const a=await beginConnection({relayUrl:url});
  const b=await beginConnection({relayUrl:url});
  const A=await approve(url,a), B=await approve(url,b);
  assert.notEqual(A.claim.deviceId,B.claim.deviceId);
  const sibling=await approve(url,await beginConnection({relayUrl:url}),A.claim.deviceToken);
  assert.equal(sibling.claim.deviceId,A.claim.deviceId);
  for(const c of [A,B,sibling]) {
    const headers=apiHeaders(c.config.apiKey);
    const devices=await httpJson(url+'/v1/devices',{headers});
    assert.deepEqual(devices.body.devices.map(d=>d.id),[c.claim.deviceId]);
    assert.equal((await httpJson(url+'/v1/pair/session',{method:'POST',headers,body:{name:'bad'}})).status,401);
    assert.equal((await httpJson(url+'/v1/devices/'+c.claim.deviceId,{method:'DELETE',headers})).status,401);
  }
  const cross=await httpJson(url+'/v1/call',{method:'POST',headers:apiHeaders(A.config.apiKey),body:{device:B.claim.deviceId,envelope:fakeEnvelope(A.config.agentId)}});
  assert.equal(cross.status,403);
  const wrongAgent=await httpJson(url+'/v1/call',{method:'POST',headers:apiHeaders(A.config.apiKey),body:{device:A.claim.deviceId,envelope:fakeEnvelope(sibling.config.agentId)}});
  assert.equal(wrongAgent.status,403);
  const legacy=await pairSession(url,apiKey);
  assert.ok(legacy.claim.deviceId);
}));

test('pair session token cannot authorize another session or mutate the agent message',()=>withRelay(async({url})=>{
  const a=(await httpJson(url+'/v1/pair/connect',{method:'POST',body:{}})).body;
  const b=(await httpJson(url+'/v1/pair/connect',{method:'POST',body:{}})).body;
  const headers=apiHeaders(a.token);
  assert.equal((await httpJson(url+'/v1/devices',{headers})).status,401);
  assert.equal((await httpJson(`${url}/v1/pair/session/${b.sessionId}/agent`,{method:'PUT',headers,body:{agentId:'agt_a',msg:'test'}})).status,401);
  const route=`${url}/v1/pair/session/${a.sessionId}/agent`;
  assert.equal((await httpJson(route,{method:'PUT',headers,body:{agentId:'agt_a',msg:'test'}})).status,200);
  assert.equal((await httpJson(route,{method:'PUT',headers,body:{agentId:'agt_b',msg:'test'}})).status,409);
  assert.equal((await httpJson(`${url}/v1/pair/session/${a.sessionId}/confirm`,{method:'PUT',headers,body:{confirm:'test'}})).status,409);
}));

test('phone can revoke one assistant without affecting its other connections',()=>withRelay(async({url})=>{
  const A=await approve(url,await beginConnection({relayUrl:url}));
  const B=await approve(url,await beginConnection({relayUrl:url}),A.claim.deviceToken);
  const revoke=()=>httpJson(url+'/v1/device/revoke-connection',{method:'POST',headers:deviceHeaders(A.claim.deviceToken),body:{agentId:A.config.agentId}});
  assert.equal((await revoke()).status,200);assert.equal((await revoke()).status,200);
  assert.equal((await httpJson(url+'/v1/devices',{headers:apiHeaders(A.config.apiKey)})).status,401);
  assert.equal((await httpJson(url+'/v1/devices',{headers:apiHeaders(B.config.apiKey)})).status,200);
}));

test('wrong phone proof cancels setup and never enables a connection',()=>withRelay(async({url})=>{
 const c=await beginConnection({relayUrl:url});
 const session=c.code.split('-')[0],bob=new Spake2('bob',BOB_NAME,ALICE_NAME);
 const claim=await httpJson(url+'/v1/pair/session/'+session+'/device',{method:'POST',body:{msg:b64url(bob.generateMsg(Buffer.from('WRNG-WRNGWR')))}});
 const key=linkKey(bob.processMsg(unb64url(claim.body.agentMsg)));
 await httpJson(url+'/v1/pair/session/'+session+'/device-confirm',{method:'PUT',headers:deviceHeaders(claim.body.deviceToken),body:{confirm:b64url(confirmB(key))}});
 await assert.rejects(c.poll(),/code did not match/);
 assert.equal((await httpJson(url+'/v1/pair/session/'+session+'/confirm',{headers:deviceHeaders(claim.body.deviceToken)})).status,401);
}));

test('confirmation response loss can retry safely without deriving a second link',()=>withRelay(async({url})=>{
 let dropped=false;
 const c=await beginConnection({relayUrl:url,fetchImpl:async(u,opts)=>{
   const response=await fetch(u,opts);
   if(u.endsWith('/confirm')&&opts.method==='PUT'&&!dropped){dropped=true;throw new Error('lost response');}
   return response;
 }});
 const session=c.code.split('-')[0],bob=new Spake2('bob',BOB_NAME,ALICE_NAME);
 const claim=await httpJson(url+'/v1/pair/session/'+session+'/device',{method:'POST',body:{msg:b64url(bob.generateMsg(Buffer.from(c.code)))}});
 const key=linkKey(bob.processMsg(unb64url(claim.body.agentMsg)));
 await httpJson(url+'/v1/pair/session/'+session+'/device-confirm',{method:'PUT',headers:deviceHeaders(claim.body.deviceToken),body:{confirm:b64url(confirmB(key))}});
 await assert.rejects(c.poll(),/lost response/);
 const cfg=await c.poll();assert.equal(cfg.links[cfg.device].linkKey,b64url(key));
 assert.equal((await httpJson(url+'/v1/devices',{headers:apiHeaders(cfg.apiKey)})).status,200);
}));

test('older phone alerts reach the event feed without notification or inbox contents',async()=>withRelay(async({url,apiKey})=>{
  const {claim}=await pairSession(url,apiKey);
  for(const type of ['notification_received','share_received','battery_low']){
    const posted=await httpJson(url+'/v1/device/events',{method:'POST',headers:deviceHeaders(claim.deviceToken),
      body:{type,payload:{title:'fixture',text:'private example',files:[{name:'photo.jpg'}],percent:12,threshold:15}}});
    assert.equal(posted.status,200);
  }
  const feed=await httpJson(url+'/v1/events',{headers:apiHeaders(apiKey)});
  assert.equal(feed.status,200);
  assert.deepEqual(feed.body.events.map(e=>e.payload),[{},{},{percent:12,threshold:15}]);
}));

test('revoking a phone link closes its stream, cancels queued input and preserves the other link',async()=>withRelay({webhookLookup:async()=>[{address:'1.1.1.1',family:4}]},async({url})=>{
  const a=await approve(url,await beginConnection({relayUrl:url}));
  const b=await approve(url,await beginConnection({relayUrl:url}),a.claim.deviceToken);
  const headers=apiHeaders(a.config.apiKey),other=apiHeaders(b.config.apiKey);
  const device=deviceHeaders(a.claim.deviceToken);
  await httpJson(url+'/v1/device/hello',{method:'POST',headers:device,body:{model:'Fixture',sdk:35}});
  const hook=url+'/v1/events/webhooks';
  assert.equal((await httpJson(hook,{method:'POST',headers,body:{url:'https://fixture.example/notice'}})).status,200);
  assert.equal((await httpJson(hook,{headers:other})).body.webhook,null);
  const stream=await fetch(url+'/v1/events/stream',{headers,signal:AbortSignal.timeout(5000)});
  const reader=stream.body.getReader();
  assert.equal((await reader.read()).done,false);
  const queue=(link,id)=>httpJson(url+'/v1/jobs',{method:'POST',headers:apiHeaders(link.config.apiKey),body:{
    id,device:link.claim.deviceId,envelope:fakeEnvelope(link.config.agentId)
  }});
  assert.equal((await queue(a,'discarded_fixture_01')).status,202);
  assert.equal((await queue(b,'preserved_fixture_01')).status,202);
  assert.equal((await httpJson(url+'/v1/device/revoke-connection',{method:'POST',headers:device,body:{agentId:a.config.agentId}})).status,200);
  assert.equal((await reader.read()).done,true);
  const job=await httpJson(url+'/v1/device/next',{method:'POST',headers:device,body:{}});
  assert.equal(job.body.id,'preserved_fixture_01');
  assert.equal((await httpJson(url+'/v1/jobs/'+job.body.id+'/received',{method:'POST',headers:other})).status,409);
}));
