// Checks the bundled schema with the server that the YAML extension uses
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { TextDocument } from "vscode-languageserver-textdocument";
import { getLanguageService } from "yaml-language-server";

const read = (path) => JSON.parse(readFileSync(new URL(path, import.meta.url), "utf8"));
const { contributes } = read("../package.json");

const service = getLanguageService({
  schemaRequestService: (uri) => Promise.reject(new Error(`Unexpected request for ${uri}`)),
  workspaceContext: { resolveRelativePath: (path, base) => new URL(path, base).toString() },
  // The server catches its own errors and only reports them here, so without this every file looks valid
  telemetry: {
    sendError: (_name, error) => {
      throw error;
    },
  },
});
service.configure({
  validate: true,
  completion: true,
  customTags: contributes.configurationDefaults["yaml.customTags"],
  schemas: [
    {
      uri: "file:///tavern.schema.json",
      // The YAML extension adds the slash
      fileMatch: contributes.yamlValidation[0].fileMatch.map((pattern) => `/${pattern}`),
      schema: read("../tavern.schema.json"),
    },
  ],
});

// The server caches documents by URI and version, so each one needs a new version
let version = 0;
const document = (text) => TextDocument.create("file:///repo/tests/test_x.tavern.yaml", "yaml", ++version, text);

/** The text of each problem in the file. */
async function problems(text) {
  const doc = document(text);
  return (await service.doValidation(doc, false)).map((problem) => doc.getText(problem.range));
}

const stage = (response, extra = "") => `
test_name: Get a user
stages:
  - name: Get it
${extra}    request:
      url: "{host}/users/1"
      method: GET
    response:
      ${response}
`;

test("accepts a valid HTTP test", async () => {
  assert.deepEqual(await problems(stage("status_code: 200")), []);
});

for (const response of [
  "status_code: !anyint",
  'status_code: !int "{code}"',
  "status_code: !int 200",
  "json: !include body.yaml",
  "json: !force_original_structure {a: 1}",
  'json: !force_format_include "{body}"',
  "headers: !include headers.yaml",
  "json: {a: !anything , b: !approx 1.5, c: !re_match 'a+'}",
]) {
  test(`accepts ${response}`, async () => {
    assert.deepEqual(await problems(stage(response)), []);
  });
}

test("accepts Starlark scripts", async () => {
  assert.deepEqual(await problems(stage("status_code: 200", "    if: '{x} > 2'\n")), []);
  assert.deepEqual(await problems(stage("status_code: 200", "    if: !include check.star\n")), []);
});

test("does not report a backend without a module", async () => {
  const text = `
test_name: Send a message
paho-mqtt:
  client:
    transport: tcp
stages:
  - name: Send it
    mqtt_publish:
      topic: /ping
    mqtt_response:
      topic: /pong
`;
  assert.deepEqual(await problems(text), []);
});

test("reports only the mistake", async () => {
  assert.deepEqual(await problems(stage("status_code: abc")), ["abc"]);
  assert.deepEqual(await problems(stage("status_cod: 200")), ["status_cod"]);
});

test("checks references to stages", async () => {
  const reference = (key) => `test_name: Reuse a stage\nstages:\n  - type: ref\n    ${key}: login\n`;
  assert.deepEqual(await problems(reference("id")), []);
  assert.notDeepEqual(await problems(reference("idd")), []);
});

test("completes the keys of a stage", async () => {
  const text = "test_name: x\nstages:\n  - name: y\n    re";
  const { items } = await service.doComplete(document(text), { line: 3, character: 6 }, false);
  const labels = items.map((item) => item.label);
  for (const key of ["request", "response", "retry_until"]) assert.ok(labels.includes(key), key);
});
