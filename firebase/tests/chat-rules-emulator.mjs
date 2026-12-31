/** Synthetic local-only official Firestore emulator rules tests.
 * java -jar cloud-firestore-emulator.jar --host 127.0.0.1 --port 8081 --project_id demo-daf-chat --single_project_mode true --rules firebase/firestore.rules
 * node firebase/tests/chat-rules-emulator.mjs
 */
import assert from "node:assert/strict";
import {createHash} from "node:crypto";
const PROJECT="demo-daf-chat", HOST="http://127.0.0.1:8081";
const BASE=HOST+"/v1/projects/"+PROJECT+"/databases/(default)/documents";
const PREFIX="projects/"+PROJECT+"/databases/(default)/documents/";
const owner="synthetic-owner",driver="synthetic-driver",other="synthetic-other",newDriver="synthetic-replacement";
const generation=createHash("sha256").update("synthetic-generation").digest("hex");
const newGen=createHash("sha256").update("synthetic-replacement").digest("hex");
const pair="gpsPairs/"+owner, control="gpsControl/owner";
const chat=(g=generation)=>pair+"/chat/"+g;
const msg=(id,g=generation)=>chat(g)+"/messages/"+id;
const pres=(uid,g=generation)=>chat(g)+"/presence/"+uid;
let passed=0;
function auth(uid){
 if(uid===null)return {};
 if(uid==="EMULATOR_ADMIN")return {Authorization:"Bearer owner"};
 const t=Math.floor(Date.now()/1000), enc=v=>Buffer.from(JSON.stringify(v)).toString("base64url");
 return {Authorization:"Bearer "+enc({alg:"none",typ:"JWT"})+"."+enc({iss:"https://securetoken.google.com/"+PROJECT,
   aud:PROJECT,iat:t,exp:t+3600,sub:uid,user_id:uid,firebase:{sign_in_provider:"anonymous",identities:{}}})+"."};
}
function field(v){
 if(v instanceof Date)return {timestampValue:v.toISOString()};
 if(Buffer.isBuffer(v))return {bytesValue:v.toString("base64")};
 if(v===null)return {nullValue:null};
 if(typeof v==="string")return {stringValue:v};
 if(typeof v==="boolean")return {booleanValue:v};
 if(typeof v==="number")return Number.isInteger(v)?{integerValue:String(v)}:{doubleValue:v};
 throw Error("unsupported value");
}
function write(path,data,server=[],mask=null){
 const w={update:{name:PREFIX+path,fields:Object.fromEntries(Object.entries(data).map(([k,v])=>[k,field(v)]))}};
 if(mask!==null)w.updateMask={fieldPaths:mask};
 if(server.length)w.updateTransforms=server.map(fieldPath=>({fieldPath,setToServerValue:"REQUEST_TIME"}));
 return w;
}
const del=path=>({delete:PREFIX+path});
const patch=(path,data,server=[])=>write(path,data,server,[...Object.keys(data)]);
async function req(method,url,uid,body){
 const r=await fetch(url,{method,headers:{"Content-Type":"application/json",...auth(uid)},
   ...(body===undefined?{}:{body:JSON.stringify(body)})});
 const t=await r.text();let json;try{json=JSON.parse(t)}catch{json=t}return {status:r.status,json};
}
const commit=(uid,...writes)=>req("POST",BASE+":commit",uid,{writes});
const get=(uid,path)=>req("GET",BASE+"/"+path,uid);
const query=(uid,g=generation,limit=20)=>req("POST",BASE+"/"+chat(g)+":runQuery",uid,
 {structuredQuery:{from:[{collectionId:"messages"}],
  orderBy:[{field:{fieldPath:"sentAt"},direction:"ASCENDING"},{field:{fieldPath:"__name__"},direction:"ASCENDING"}],
  ...(limit===null?{}:{limit})}});
async function ok(name,promise,expected=[200]){
 const res=await promise;assert.ok(expected.includes(res.status),name+":"+JSON.stringify(res).slice(0,600));
 console.log("PASS",name);passed++;return res;
}
const deny=(n,p)=>ok(n,p,[401,403]);
function text(id="m1",overrides={}){
 return {id,senderUid:owner,recipientUid:driver,generation,kind:"TEXT",text:"Synthetic hello",
   lat:null,lon:null,filename:null,mime:null,bytes:null,clientCreatedAtMillis:Date.now()-1000,
   deliveredAt:null,readAt:null,...overrides};
}
function create(uid,id,data,g=generation){return commit(uid,write(msg(id,g),data,["sentAt"]));}
function presence(uid,docUid=uid,g=generation,extra={}){return commit(uid,write(pres(docUid,g),{uid:docUid,...extra},["lastSeenAt"]));}
await ok("isolated local emulator cleared",req("DELETE",HOST+"/emulator/v1/projects/"+PROJECT+"/databases/(default)/documents","EMULATOR_ADMIN"));
await ok("admin provisions one owner",commit("EMULATOR_ADMIN",write(control,{ownerUid:owner})));
await ok("admin seeds synthetic vacant pairing",commit("EMULATOR_ADMIN",write(pair,{ownerUid:owner,driverUid:"",generation,expiresAt:new Date(Date.now()+600000)},["updatedAt"])));
await deny("unpaired owner cannot message",create(owner,"m1",text()));
await deny("unpaired driver cannot message",create(driver,"m1",text("m1",{senderUid:driver,recipientUid:owner})));
await ok("admin seeds exact paired identities",commit("EMULATOR_ADMIN",write(pair,{ownerUid:owner,driverUid:driver,generation,expiresAt:new Date(Date.now()+600000)},["updatedAt"])));
await deny("unauthenticated cannot create",create(null,"m1",text()));
await deny("third party cannot send",create(other,"m1",text("m1",{senderUid:other})));
await deny("owner cannot impersonate driver",create(owner,"m1",text("m1",{senderUid:driver,recipientUid:owner})));
await deny("owner cannot choose nonpeer destination",create(owner,"m1",text("m1",{recipientUid:other})));
await deny("message wrong ID denied",create(owner,"m1",text("different")));
await deny("message wrong generation denied",create(owner,"m1",text("m1",{generation:newGen})));
await deny("message extra fields denied",create(owner,"m1",text("m1",{extra:"unnecessary"})));
await deny("fake read receipt at creation denied",create(owner,"m1",text("m1",{readAt:new Date()})));
await deny("fake delivery receipt at creation denied",create(owner,"m1",text("m1",{deliveredAt:new Date()})));
await deny("client-controlled sentAt denied",commit(owner,write(msg("m1"),{...text(),sentAt:new Date(Date.now()-1000)})));
await deny("future client time denied",create(owner,"m1",text("m1",{clientCreatedAtMillis:Date.now()+999999})));
await deny("expired local message denied",create(owner,"m1",text("m1",{clientCreatedAtMillis:Date.now()-2592001000})));
await deny("oversized text denied",create(owner,"m1",text("m1",{text:"x".repeat(4001)})));
await deny("empty text denied",create(owner,"m1",text("m1",{text:""})));
await deny("text cannot smuggle latent location",create(owner,"m1",text("m1",{lat:1,lon:2})));
await ok("owner sends text",create(owner,"m1",text()));
await ok("owner reads own sent message",get(owner,msg("m1")));
await ok("recipient reads owner message",get(driver,msg("m1")));
await deny("third party cannot read even exact document",get(other,msg("m1")));
await deny("unauthenticated read denied",get(null,msg("m1")));
await deny("owner payload is immutable",commit(owner,patch(msg("m1"),{text:"changed"})));
await deny("recipient payload is immutable",commit(driver,patch(msg("m1"),{text:"changed"})));
await deny("sender cannot forge delivered",commit(owner,patch(msg("m1"),{},["deliveredAt"])));
await deny("recipient cannot read before delivery",commit(driver,patch(msg("m1"),{},["readAt"])));
await deny("recipient cannot write client-controlled receipt",commit(driver,patch(msg("m1"),{deliveredAt:new Date(Date.now()-3000)})));
await ok("recipient confirms actual durable delivery",commit(driver,patch(msg("m1"),{},["deliveredAt"])));
await ok("recipient subsequently confirms read",commit(driver,patch(msg("m1"),{},["readAt"])));
await deny("read receipt cannot reset",commit(driver,patch(msg("m1"),{readAt:null})));
await deny("delivery receipt cannot be overwritten",commit(driver,patch(msg("m1"),{},["deliveredAt"])));
await deny("recipient cannot delete",commit(driver,del(msg("m1"))));
await deny("sender cannot delete message",commit(owner,del(msg("m1"))));
await ok("driver sends text",create(driver,"m2",text("m2",{senderUid:driver,recipientUid:owner})));
await ok("owner recipient can acknowledge read+delivery together",commit(owner,patch(msg("m2"),{},["deliveredAt","readAt"])));
await deny("write same ID again denied (client exact get handles idempotence)",create(driver,"m2",text("m2",{senderUid:driver,recipientUid:owner})));
await ok("owner bounded conversation query",query(owner));
await ok("driver bounded conversation query",query(driver));
await deny("third party query denied",query(other));
await deny("unbounded query denied",query(owner,generation,null));
await deny("query exceeding page limit denied",query(owner,generation,21));
await deny("cross-generation query denied",query(owner,newGen));
const loc=(id,overrides={})=>text(id,{kind:"LOCATION",text:null,lat:0,lon:0,...overrides});
await deny("location out of bounds denied",create(owner,"l1",loc("l1",{lat:91})));
await deny("location missing longitude denied",create(owner,"l1",loc("l1",{lon:null})));
await ok("explicit location supports legitimate 0,0",create(owner,"l1",loc("l1")));
await deny("oversized freight summary denied",create(owner,"f1",text("f1",{kind:"FREIGHT",text:"x".repeat(1501)})));
await ok("explicit freight summary",create(owner,"f1",text("f1",{kind:"FREIGHT",text:"Synthetic freight, no real load"})));
const media=(id,overrides={})=>text(id,{kind:"ATTACHMENT",text:null,filename:"synthetic.pdf",mime:"application/pdf",bytes:Buffer.from("%PDF-synthetic"),...overrides});
await deny("unsafe MIME denied",create(owner,"a1",media("a1",{filename:"x.exe",mime:"application/octet-stream"})));
await deny("wrong video suffix",create(owner,"v1",media("v1",{filename:"x.m4a",mime:"video/mp4"})));
await deny("oversize video",create(owner,"v1",media("v1",{filename:"x.mp4",mime:"video/mp4",bytes:Buffer.alloc(262145)})));
await ok("bounded MP4 accepted",create(owner,"v1",media("v1",{filename:"x.mp4",mime:"video/mp4",bytes:Buffer.alloc(262144)})));
await deny("unsupported WebP denied",create(owner,"a1",media("a1",{filename:"x.webp",mime:"image/webp"})));
await deny("mismatched suffix denied",create(owner,"a1",media("a1",{filename:"x.exe"})));
await deny("path segment filename denied",create(owner,"a1",media("a1",{filename:"../synthetic.pdf"})));
await deny("zero length attachment denied",create(owner,"a1",media("a1",{bytes:Buffer.alloc(0)})));
await deny("attachment beyond 256 KiB denied",create(owner,"a1",media("a1",{bytes:Buffer.alloc(262145)})));
await ok("attachment exactly 256 KiB accepted",create(owner,"a1",media("a1",{bytes:Buffer.alloc(262144)})));
await ok("audio m4a accepted",create(owner,"a2",media("a2",{filename:"voice.m4a",mime:"audio/mp4"})));
await deny("presence can't impersonate peer",presence(owner,driver));
await deny("third party cannot publish presence",presence(other));
await deny("presence no extra status field",presence(owner,owner,generation,{online:true}));
await ok("owner publishes server activity timestamp",presence(owner));
await ok("driver reads exact peer last-seen",get(driver,pres(owner)));
await deny("intruder cannot read peer last-seen",get(other,pres(owner)));
await deny("presence enumeration denied",req("GET",BASE+"/"+chat()+"/presence",owner));
await ok("driver has own presence",presence(driver));
await ok("admin simulates unpair + re-pair",commit("EMULATOR_ADMIN",write(pair,{ownerUid:owner,driverUid:newDriver,generation:newGen,expiresAt:new Date(Date.now()+600000)},["updatedAt"])));
await deny("former driver cannot read old message",get(driver,msg("m1")));
await deny("owner cannot read revoked previous generation",get(owner,msg("m1")));
await deny("replacement driver cannot read previous generation",get(newDriver,msg("m1")));
await deny("former driver cannot send new generation",create(driver,"new1",text("new1",{senderUid:driver,recipientUid:owner,generation:newGen}),newGen));
await deny("former driver cannot acknowledge older message",commit(driver,patch(msg("m1"),{},["readAt"])));
await ok("owner can message replacement only under new generation",create(owner,"new1",text("new1",{recipientUid:newDriver,generation:newGen}),newGen));
await ok("new driver can read new generation",get(newDriver,msg("new1",newGen)));
await deny("old generation presence denied",get(owner,pres(driver)));
console.log("CHAT RULES PASS",passed+"/"+passed);
