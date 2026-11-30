import test from "node:test";
import assert from "node:assert/strict";
import {requireAdmin} from "../src/security.js";
test("non-admin is forbidden",()=>{let code=0;let body;const res={status(n){code=n;return this;},json(v){body=v;return this;}};requireAdmin({auth:{role:"user"}},res,()=>assert.fail("next called"));assert.equal(code,403);assert.equal(body.error,"دسترسی مدیر لازم است");});
test("verified admin passes",()=>{let next=false;requireAdmin({auth:{role:"admin"}},{},()=>{next=true;});assert.equal(next,true);});
