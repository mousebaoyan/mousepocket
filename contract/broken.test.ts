// A small site and an app that uses it: each change here would break phones that have the app already.
import assert from "node:assert/strict";
import { test } from "node:test";
import { broken, type Contract, type Document } from "./broken.ts";

const contract: Contract = {
  calls: [
    { call: "GET /camps", query: { view: "open|over", "page?": "integer", limit: "500" }, answer: { items: ["Camp"] } },
    { call: "PUT /camps/{}", body: { stage: "want|applied", "note?": "string", until: "integer|null", dates: [{ day: "string" }] } },
  ],
  types: { Camp: { id: "integer", "name?": "string" } },
};

function site() {
  const camp = { type: "object", required: ["id", "name"], properties: { id: { type: "integer" }, name: { type: ["string", "null"] } } };
  const change = {
    type: "object",
    required: ["stage", "until", "dates"],
    properties: {
      stage: { type: "string", enum: ["want", "applied", "failed"] },
      note: { type: "string" },
      until: { type: ["integer", "null"] },
      dates: { type: "array", items: { type: "object", required: ["day"], properties: { day: { type: "string" } } } },
    },
  };
  const list = { type: "object", required: ["items"], properties: { items: { type: "array", items: { $ref: "#/components/schemas/Camp" } } } };
  return {
    paths: {
      "/camps": {
        get: {
          parameters: [
            { name: "view", in: "query", required: true, schema: { type: "string", enum: ["open", "over"] } },
            { name: "page", in: "query", required: false, schema: { type: "integer" } },
            { name: "limit", in: "query", required: false, schema: { type: "integer", minimum: 1, maximum: 500 } },
          ],
          responses: { 200: { content: { "application/json": { schema: list } } } },
        },
      },
      "/camps/{id}": { put: { requestBody: { content: { "application/json": { schema: change } } }, responses: { 204: {} } } },
    },
    components: { schemas: { Camp: camp } },
  };
}

type Site = ReturnType<typeof site>;
const query = (s: Site) => s.paths["/camps"].get.parameters;
const sent = (s: Site) => s.paths["/camps/{id}"].put.requestBody.content["application/json"].schema;

test("a site that has everything is fine, and so is one that has more", () => {
  const s = site();
  assert.deepEqual(broken(contract, s as Document), []);
  Object.assign(s.components.schemas.Camp.properties, { place: { type: "string" } });
  sent(s).properties.stage.enum.push("won");
  assert.deepEqual(broken(contract, s as Document), []);
});

const changes: [string, (s: Site) => void][] = [
  ["GET /camps? now has to be sent sort", (s) => query(s).push({ name: "sort", in: "query", required: true, schema: { type: "string", enum: ["day"] } })],
  ["GET /camps? now has to be sent page", (s) => (query(s)[1]!.required = true)],
  ["GET /camps? limit no longer takes 500", (s) => (query(s)[2]!.schema.maximum = 100)],
  ["GET /camps? view no longer takes over", (s) => query(s)[0]!.schema.enum!.pop()],
  ["GET /camps.items[] (Camp).id is gone", (s) => Reflect.deleteProperty(s.components.schemas.Camp.properties, "id")],
  ["GET /camps.items[] (Camp).id may be missing", (s) => s.components.schemas.Camp.required.shift()],
  ["GET /camps.items[] (Camp).name is boolean, not string", (s) => (s.components.schemas.Camp.properties.name.type = ["boolean"])],
  ["PUT /camps/{} is gone", (s) => Reflect.deleteProperty(s.paths, "/camps/{id}")],
  ["PUT /camps/{} no longer takes note", (s) => Reflect.deleteProperty(sent(s).properties, "note")],
  ["PUT /camps/{} now has to be sent note", (s) => sent(s).required.push("note")],
  ["PUT /camps/{} stage no longer takes want", (s) => sent(s).properties.stage.enum.shift()],
  ["PUT /camps/{} until no longer takes null", (s) => (sent(s).properties.until.type = ["integer"])],
  ["PUT /camps/{} dates[] now has to be sent hour", (s) => sent(s).properties.dates.items.required.push("hour")],
];

for (const [problem, change] of changes) {
  test(problem, () => {
    const s = site();
    change(s);
    assert.deepEqual(broken(contract, s as Document), [problem]);
  });
}
