import test from "node:test";
import assert from "node:assert/strict";
import {makeRestFirestore} from "./firestore-rest.mjs";
import {DATABASE} from "./firestore-preview.mjs";
const base="https://firestore.googleapis.com/v1/"+DATABASE+"/documents";
function setup({abort=false,unknown=false}={}){
 let starts=0,commits=0;const calls=[];
 const db=makeRestFirestore({accessToken:async()=>"fixture",transport:async(url,init)=>{
  calls.push({url,method:init.method,body:init.body?JSON.parse(init.body):null});assert.equal(init.redirect,"error");assert.equal(init.headers.Authorization,"Bearer fixture");
  if(url===base+":beginTransaction")return Response.json({transaction:"fixture-"+(++starts)});
  if(url===base+":rollback")return Response.json({});
  if(url===base+":commit"){commits++;if(abort&&commits===1)return Response.json({error:{status:"ABORTED"}},{status:409});if(unknown)throw Error("network");return Response.json({writeResults:JSON.parse(init.body).writes.map(()=>({}))})}
  if(url.includes("/lsaMemberships/"))return Response.json({name:DATABASE+"/documents/lsaMemberships/student",fields:{expiryAt:{timestampValue:"2027-12-01T00:00:00Z"}}});
  return new Response(null,{status:404});
 }});
 return {db,calls,counts:()=>({starts,commits})};
}
test("named database and atomic preconditions",async()=>{const {db,calls}=setup();const a=db.collection("instamojoOrders").doc("order"),b=db.collection("instamojoPayments").doc("payment");await db.runTransaction(async tx=>{assert.equal((await tx.get(a)).exists,false);tx.create(a,{uid:"student",amountPaise:29900});tx.update(b,{status:"verified"});});const c=calls.find(x=>x.url===base+":commit").body;assert.equal(c.transaction,"fixture-1");assert.deepEqual(c.writes[0].currentDocument,{exists:false});assert.deepEqual(c.writes[1].currentDocument,{exists:true});assert.deepEqual(c.writes[1].updateMask,{fieldPaths:["status"]});assert.equal(c.writes[0].update.fields.amountPaise.integerValue,"29900");});
test("legacy timestamp decoding and no legacy mutations",async()=>{const {db,calls}=setup();const l=db.collection("lsaMemberships").doc("student");assert.equal((await l.get()).data().expiryAt.toMillis(),Date.parse("2027-12-01T00:00:00Z"));await assert.rejects(db.runTransaction(async tx=>{tx.set(l,{status:"active"})}));assert.ok(!calls.some(x=>x.url===base+":commit"));assert.throws(()=>db.collection("users"));assert.throws(()=>db.collection("instamojoOrders").doc("../other"));});
test("only known aborted transaction retried",async()=>{const f=setup({abort:true});await f.db.runTransaction(async tx=>{tx.create(f.db.collection("instamojoOrders").doc("order"),{uid:"student"})});assert.deepEqual(f.counts(),{starts:2,commits:2});const g=setup({unknown:true});await assert.rejects(g.db.runTransaction(async tx=>{tx.create(g.db.collection("instamojoOrders").doc("order"),{uid:"student"})}));assert.deepEqual(g.counts(),{starts:1,commits:1});});
test("read-only transaction rolled back, invalid references fail",async()=>{const {db,calls}=setup();await db.runTransaction(async tx=>tx.get(db.collection("instamojoOrders").doc("order")));assert.ok(calls.some(x=>x.url===base+":rollback"));await assert.rejects(db.runTransaction(async tx=>tx.get({path:"users/other"})));});
