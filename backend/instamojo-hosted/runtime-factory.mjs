// Dependency composition for a trusted runtime. No live initialization, credentials or deployment.
import {makeStudentAuth} from "./student-auth.mjs";
import {makeRestore} from "./student-restore.mjs";
import {makeProvider} from "./provider-client.mjs";
import {makeTransactionStore} from "./transaction-store.mjs";
import {makePaymentService} from "./payment-service.mjs";
import {makeHttpApi} from "./http-api.mjs";
import {DATABASE} from "./firestore-preview.mjs";
export function makeRuntime({adminAuth,db,databaseResource,providerSecrets,origin,rateLimit,readiness,transport,now=Date.now}){
 if(databaseResource!==DATABASE||typeof readiness!=="function"||typeof rateLimit!=="function")throw Error("runtime_unavailable");
 const u=new URL(origin);if(u.protocol!=="https:"||u.pathname!=="/"||u.search||u.hash||u.port||u.username||u.password)throw Error("invalid_origin");
 const authenticate=makeStudentAuth(adminAuth);
 const store=makeTransactionStore(db,{databaseResource,now});
 const provider=makeProvider({apiKey:providerSecrets?.apiKey,authToken:providerSecrets?.authToken,transport});
 if(typeof providerSecrets?.salt!=="string"||!providerSecrets.salt.trim())throw Error("runtime_unavailable");
 const restore=makeRestore({authenticate,readMembership:uid=>store.readMembership(uid),now});
 // Synchronous trusted readiness policy; defaults cannot be inferred from client or request headers.
 const service=makePaymentService({authenticate,provider,store,restore,origin:u.origin,salt:providerSecrets.salt,enabled:()=>{const r=readiness();return r?.checkoutEnabled===true&&r?.writesEnabled===true},settlementEnabled:()=>readiness()?.writesEnabled===true});
 return makeHttpApi({service,authenticate,limit:rateLimit,readiness});
}
