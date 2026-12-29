/**
 * Deterministic Firestore Local Emulator rules tests. No production endpoint,
 * no Firebase account, no real GPS or user data. Requires a running emulator:
 * java -jar cloud-firestore-emulator.jar --host 127.0.0.1 --port 8080 \
 *   --project_id demo-daf-gps --single_project_mode true --rules firebase/firestore.rules
 * node firebase/tests/rules-emulator.mjs
 */
import assert from "node:assert/strict";
import { createHash } from "node:crypto";

const PROJECT="demo-daf-gps";
const HOST="http://127.0.0.1:8080";
const BASE=`${HOST}/v1/projects/${PROJECT}/databases/(default)/documents`;
const prefix=`projects/${PROJECT}/databases/(default)/documents/`;
const owner="synthetic-owner",driver="synthetic-driver",other="synthetic-intruder",second="synthetic-driver-2";
const pair=`gpsPairs/${owner}`, latest=`${pair}/latest/location`, latestCost=`${pair}/latest/cost`, control="gpsControl/owner";
const hash = (x) => createHash("sha256").update(x).digest("hex");
const generation=hash("synthetic-test-one"), generation2=hash("synthetic-test-two");
const code=`gpsPairCodes/${generation}`,code2=`gpsPairCodes/${generation2}`;
const now=Date.now();
let passed=0;

function auth(uid) {
  if(uid===null) return {};
  if(uid==="EMULATOR_ADMIN") return {Authorization:"Bearer owner"};
  const enc=x=>Buffer.from(JSON.stringify(x)).toString("base64url");
  const t=Math.floor(Date.now()/1000);
  // Unsigned mock emulator identity; intentionally cannot authenticate to production.
  return {Authorization:`Bearer ${enc({alg:"none",typ:"JWT"})}.${enc({
    iss:`https://securetoken.google.com/${PROJECT}`,aud:PROJECT,iat:t,exp:t+3600,sub:uid,user_id:uid,
    firebase:{sign_in_provider:"anonymous",identities:{}}
  })}.`};
}
function field(v) {
  if(v instanceof Date)return {timestampValue:v.toISOString()};
  if(v===null)return {nullValue:null};
  if(typeof v==="string")return {stringValue:v};
  if(typeof v==="boolean")return {booleanValue:v};
  if(typeof v==="number")return Number.isInteger(v)?{integerValue:String(v)}:{doubleValue:v};
  throw Error("unsupported field");
}
function write(path, data, serverFields=[], mask=null) {
  const update={name:prefix+path,fields:Object.fromEntries(Object.entries(data).map(([k,v])=>[k,field(v)]))};
  const w={update};
  if(mask!==null)w.updateMask={fieldPaths:mask};
  if(serverFields.length)w.updateTransforms=serverFields.map(fieldPath=>({fieldPath,setToServerValue:"REQUEST_TIME"}));
  return w;
}
const del=path=>({delete:prefix+path});
const patch=(path,data,server=[])=>write(path,data,server,Object.keys(data));
async function req(method,url,uid,body) {
  const r=await fetch(url,{method,headers:{"Content-Type":"application/json",...auth(uid)},...(body===undefined?{}:{body:JSON.stringify(body)})});
  const txt=await r.text();
  let json;try{json=JSON.parse(txt)}catch{json=txt}
  return {status:r.status, json};
}
const commit=(uid,...writes)=>req("POST",BASE+":commit",uid,{writes});
const get=(uid,path)=>req("GET",BASE+"/"+path,uid);
async function ok(name,promise,expected=[200]) {
  const res=await promise;
  assert.ok(expected.includes(res.status),`${name}: expected ${expected}, got ${res.status} ${JSON.stringify(res.json)}`);
  console.log("PASS",name);passed++;return res;
}
async function deny(name,promise){return ok(name,promise,[401,403])}
function createPair(o,g,path){
  const expires=new Date(Date.now()+10*60*1000);
  return [
    write(`gpsPairs/${o}`,{ownerUid:o,driverUid:"",generation:g,expiresAt:expires},["updatedAt"]),
    write(path,{ownerUid:o,generation:g,expiresAt:expires,consumedBy:"",consumedAt:null},["createdAt"]),
  ];
}
function claim(o,d,c){
  return [patch(`gpsPairs/${o}`,{driverUid:d},["updatedAt"]),patch(c,{consumedBy:d},["consumedAt"])];
}
function sample(overrides={}){
  return {ownerUid:owner,driverUid:driver,generation,tripId:"synthetic-trip-1",seq:1,
    measuredAtMillis:now-10_000,stateChangedAtMillis:now-9_000,lat:35.1,lon:58.2,speedKmh:42.0,
    accuracyMeters:8.0,distanceMeters:0.0,stoppedSinceMillis:null,active:true,terminalReason:null,...overrides};
}
const gps=(uid,data)=>commit(uid,write(latest,data,["receivedAt"]));
const cost=(overrides={})=>({ownerUid:owner,driverUid:driver,generation,id:"synthetic-cost-1",tripId:"synthetic-trip-1",
  savedAtMillis:now-5000,distanceKm:"125.50",consumption:"30",fuelPrice:"1.25",roadCosts:"15.00",
  gross:null,currency:"USD",...overrides});
const shareCost=(uid,data)=>commit(uid,write(latestCost,data,["receivedAt"]));
const later=(seq,overrides={})=>sample({seq,measuredAtMillis:now-10_000+seq*100,stateChangedAtMillis:now-9_000+seq*100,distanceMeters:seq*100,...overrides});

// Clear only this local demo emulator, not a network account.
await ok("local emulator cleared",req("DELETE",`${HOST}/emulator/v1/projects/${PROJECT}/databases/(default)/documents`,"EMULATOR_ADMIN"));
await ok("admin provisions exactly one owner",commit("EMULATOR_ADMIN",write(control,{ownerUid:owner})));
await deny("unauthenticated config read",get(null,control));
await deny("intruder config read",get(other,control));
await deny("owner cannot change admin config",commit(owner,write(control,{ownerUid:other})));
await ok("approved owner reads config",get(owner,control));
await deny("unapproved owner pair creation",commit(other,...createPair(other,hash("other"),`gpsPairCodes/${hash("other")}`)));
const expiredHash=hash("synthetic-expired"),expiredCode=`gpsPairCodes/${expiredHash}`,expired=new Date(Date.now()-10000);
await deny("owner cannot issue expired invitation",commit(owner,
  write(pair,{ownerUid:owner,driverUid:"",generation:expiredHash,expiresAt:expired},["updatedAt"]),
  write(expiredCode,{ownerUid:owner,generation:expiredHash,expiresAt:expired,consumedBy:"",consumedAt:null},["createdAt"])));
await ok("admin seeds synthetic expired invitation",commit("EMULATOR_ADMIN",
  write(pair,{ownerUid:owner,driverUid:"",generation:expiredHash,expiresAt:expired},["updatedAt"]),
  write(expiredCode,{ownerUid:owner,generation:expiredHash,expiresAt:expired,consumedBy:"",consumedAt:null},["createdAt"])));
await deny("driver cannot read expired invitation",get(driver,expiredCode));
await deny("driver cannot claim expired invitation",commit(driver,...claim(owner,driver,expiredCode)));
await ok("admin clears synthetic expired invitation",commit("EMULATOR_ADMIN",del(pair),del(expiredCode)));

await deny("owner cannot create unbound code alone",commit(owner,createPair(owner,generation,code)[1]));
await ok("owner creates code and pair atomically",commit(owner,...createPair(owner,generation,code)));
await ok("driver exact code lookup",get(driver,code));
await deny("cannot enumerate codes",req("GET",BASE+"/gpsPairCodes",other));
await deny("driver cannot read pre-claim pair",get(driver,pair));
await deny("driver claim without consuming code",commit(driver,claim(owner,driver,code)[0]));
await deny("driver consume without atomic claim",commit(driver,claim(owner,driver,code)[1]));
await ok("atomic one-time claim",commit(driver,...claim(owner,driver,code)));
await ok("driver reads own pair",get(driver,pair));
await deny("second driver cannot reuse code",commit(other,...claim(owner,other,code)));
await deny("consumed code hidden from other user",get(other,code));
await ok("claim-ack recovery lookup only for existing paired driver",get(driver,code));
await deny("owner cannot replace a live driver silently",commit(owner,...createPair(owner,generation2,code2)));
await deny("owner cannot write spoofed driver location",gps(owner,sample({driverUid:owner})));
await deny("unpaired user cannot write",gps(other,sample({driverUid:other})));
await deny("driver first seq must be one",gps(driver,sample({seq:2})));
await deny("driver cannot use incorrect generation",gps(driver,sample({generation:generation2})));
await deny("driver can't forge owner",gps(driver,sample({ownerUid:other})));
await deny("bad latitude denied",gps(driver,sample({lat:91})));
await deny("active without position denied",gps(driver,sample({lat:null,lon:null,speedKmh:null,accuracyMeters:null})));
await deny("unexpected extra field denied",gps(driver,sample({extra:"private"})));
await deny("future state timestamp denied",gps(driver,sample({stateChangedAtMillis:Date.now()+999999})));
await ok("paired driver creates valid sample",gps(driver,sample()));
await ok("owner sees current GPS",get(owner,latest));
await deny("even paired driver cannot read published GPS",get(driver,latest));
await deny("third party cannot read GPS",get(other,latest));
await deny("unauthenticated GPS denied",get(null,latest));
await deny("owner can't list latest collection",req("GET",BASE+"/"+pair+"/latest",owner));
await deny("owner cannot forge cost share",shareCost(owner,cost({driverUid:owner})));
await deny("unpaired third party cannot write cost",shareCost(other,cost({driverUid:other})));
await deny("wrong generation cost denied",shareCost(driver,cost({generation:generation2})));
await deny("cost numeric type rejected; exact strings only",shareCost(driver,cost({fuelPrice:1.25})));
await deny("zero distance cost denied",shareCost(driver,cost({distanceKm:"0.000"})));
await deny("negative fuel expense denied",shareCost(driver,cost({fuelPrice:"-1"})));
await deny("negative consumption denied",shareCost(driver,cost({consumption:"-30"})));
await deny("amount over bound denied",shareCost(driver,cost({roadCosts:"1000000000001"})));
await deny("exponent decimal denied",shareCost(driver,cost({gross:"1e6"})));
await deny("unsupported currency denied",shareCost(driver,cost({currency:"FAKE"})));
await deny("unnecessary personal data rejected",shareCost(driver,cost({secret:"fake"})));
await deny("future cost savedAt denied",shareCost(driver,cost({savedAtMillis:Date.now()+999999})));
await ok("explicit authorized cost share, nullable gross",shareCost(driver,cost()));
await ok("owner reads shared cost",get(owner,latestCost));
await deny("paired driver cannot read published cost",get(driver,latestCost));
await deny("third party cannot read cost",get(other,latestCost));
await deny("unauthenticated cost read denied",get(null,latestCost));
await ok("exact same-id cost replay idempotent",shareCost(driver,cost()));
await deny("same id can't alter cost payload",shareCost(driver,cost({fuelPrice:"2.00"})));
await ok("newer authorized cost replaces latest cost",shareCost(driver,cost({id:"synthetic-cost-2",savedAtMillis:now-4000,tripId:null,gross:"800.00"})));
await deny("older cost can't overwrite newer record",shareCost(driver,cost()));

await ok("idempotent exact replay",gps(driver,sample()));
await ok("advance sequence",gps(driver,later(2)));
await deny("old sequence cannot overwrite newer sample",gps(driver,sample()));
await deny("cannot change payload with same sequence",gps(driver,later(2,{lat:40})));
await deny("distance cannot decrease",gps(driver,later(3,{distanceMeters:1})));
await ok("pause terminal",gps(driver,later(3,{active:false,terminalReason:"PAUSED"})));
await ok("explicit same-trip resume",gps(driver,later(4)));
await ok("finish terminal",gps(driver,later(5,{active:false,terminalReason:"FINISHED"})));
await deny("finished trip cannot resume",gps(driver,later(6)));
await ok("new trip may start at one after old finish",gps(driver,later(7,{tripId:"synthetic-trip-2",seq:1,distanceMeters:0})));
await deny("older trip cannot overwrite latest",gps(driver,later(6)));
await deny("revoke terminal may not retain position/distance",gps(driver,later(8,{tripId:"synthetic-trip-2",seq:2,active:false,terminalReason:"REVOKED"})));
await ok("location-free revoke terminal",gps(driver,later(8,{tripId:"synthetic-trip-2",seq:2,active:false,terminalReason:"REVOKED",lat:null,lon:null,speedKmh:null,accuracyMeters:null,distanceMeters:0})));
await ok("new trip location-free revoke after purging unsent rows",gps(driver,later(9,{tripId:"synthetic-trip-3",seq:7,active:false,terminalReason:"REVOKED",lat:null,lon:null,speedKmh:null,accuracyMeters:null,distanceMeters:0})));
await deny("driver cannot revoke without deleting latest",commit(driver,patch(pair,{driverUid:""},["updatedAt"])));
await deny("driver revoke must delete shared cost too",commit(driver,patch(pair,{driverUid:""},["updatedAt"]),del(latest)));
await ok("driver revokes atomically and deletes GPS and cost",commit(driver,patch(pair,{driverUid:""},["updatedAt"]),del(latest),del(latestCost)));
await deny("revoked driver cannot write",gps(driver,sample()));
await deny("revoked driver cannot write cost",shareCost(driver,cost()));
await deny("owner cost access blocked while unpaired",get(owner,latestCost));
await deny("owner location access blocked while unpaired",get(owner,latest));
await deny("old consumed code cannot re-pair",commit(second,...claim(owner,second,code)));
await ok("owner issues replacement code",commit(owner,...createPair(owner,generation2,code2),del(code)));
await ok("new driver claims new generation",commit(second,...claim(owner,second,code2)));
await deny("old driver denied after new pair",gps(driver,sample()));
await ok("location-free revoke with no server sample after local purge",gps(second,sample({driverUid:second,generation:generation2,seq:7,active:false,terminalReason:"REVOKED",lat:null,lon:null,speedKmh:null,accuracyMeters:null,distanceMeters:0})));
await ok("new driver generation publishes new trip",gps(second,later(9,{driverUid:second,generation:generation2,tripId:"synthetic-second-trip",seq:1,distanceMeters:0})));
await deny("old-generation cost denied",shareCost(driver,cost()));
await ok("new-generation explicit cost allowed",shareCost(second,cost({driverUid:second,generation:generation2})));
await ok("admin rotates approved owner to synthetic new UID",commit("EMULATOR_ADMIN",write(control,{ownerUid:other})));
await deny("old owner loses GPS access after admin rotation",get(owner,latest));
await deny("old owner loses cost access after admin rotation",get(owner,latestCost));
await deny("old owner-generation driver loses write access",gps(second,sample({driverUid:second,generation:generation2})));
await ok("admin restores original synthetic owner for cleanup",commit("EMULATOR_ADMIN",write(control,{ownerUid:owner})));

await deny("owner cannot revoke pair while retaining latest",commit(owner,del(pair)));
await deny("owner revoke must delete shared cost too",commit(owner,del(latest),del(code2),del(pair)));
await ok("owner atomically revokes pair and latest GPS/cost",commit(owner,del(latest),del(latestCost),del(code2),del(pair)));
await deny("new driver denied after owner revoke",gps(second,sample({driverUid:second,generation:generation2})));
await deny("owner config/invitation list forbidden",req("GET",BASE+"/gpsControl",owner));
console.log(`RULES TESTS PASSED: ${passed}`);
