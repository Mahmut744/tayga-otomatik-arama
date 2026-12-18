import test from "node:test";
import assert from "node:assert/strict";
import { callUrl } from "./callRequest.ts";
const now = Date.parse("2026-12-18T10:00:00Z");
const at = (phone, created_at = "2026-12-18T09:59:00Z") => callUrl({ phone, created_at }, now);
test("geçerli numaralar", () => {
  assert.equal(at("05320000000"), "tel:05320000000");
  assert.equal(at("+905320000000"), "tel:+905320000000");
  assert.equal(at("4440000", "2026-12-18T09:59:00.123456+00:00"), "tel:4440000");
});
test("geçersiz ya da özel kodlu numara açılmaz", () => {
  for (const p of ["", "*21*0532#", "0532,1", "tel:0532", null]) assert.equal(at(p), null);
  assert.equal(callUrl(null, now), null);
});
test("eski ya da tarihsiz istek açılmaz", () => {
  assert.equal(at("05320000000", "2026-12-18T09:49:00Z"), null);
  assert.equal(at("05320000000", "yok"), null);
});
