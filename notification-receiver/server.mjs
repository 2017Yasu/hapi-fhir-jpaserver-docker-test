// FHIR サーバーからの通知を受け取り、ブラウザの画面に表示するデモ用サーバー
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { createServer } from "node:http";
import { setTimeout as sleep } from "node:timers/promises";

const PORT = 8080;
const FHIR_BASE_URL = process.env.FHIR_BASE_URL ?? "http://fhir:8080/fhir";
// コンテナ内に保存するので、stop / start では残り、down で消える
const HISTORY_FILE = process.env.HISTORY_FILE ?? "/tmp/notifications.json";
const NOTIFICATION_PATH = /^\/critical-lab-results\/Observation\/[^/]+$/;
const LOOKUP_ATTEMPTS = 3;
const LOOKUP_INTERVAL_MS = 2000;

const indexHtml = readFileSync(new URL("./index.html", import.meta.url));
const notifications = existsSync(HISTORY_FILE)
    ? JSON.parse(readFileSync(HISTORY_FILE, "utf8"))
    : [];
const browsers = new Set();

// 7.0 が 7 にならないように、数値は元の表記のまま保持する
function parseFhirJson(text) {
    return JSON.parse(text, (_key, value, { source }) =>
        typeof value === "number" ? JSON.rawJSON(source) : value);
}

function toNotification(observation) {
    const range = observation.referenceRange?.[0];
    return {
        id: observation.id,
        versionId: observation.meta?.versionId,
        item: observation.code?.text ?? observation.code?.coding?.[0]?.code,
        value: observation.valueQuantity?.value?.rawJSON,
        unit: observation.valueQuantity?.unit,
        low: range?.low?.value?.rawJSON,
        high: range?.high?.value?.rawJSON,
        interpretation: observation.interpretation?.[0]?.coding?.[0]?.code,
        effectiveDateTime: observation.effectiveDateTime,
        receivedAt: new Date().toISOString(),
        count: 1,
        // pending: 患者と医師を取得中, done: 取得済み, failed: 取得できなかった
        lookup: "pending",
        patient: null,
        practitioner: null,
        json: JSON.stringify(observation, null, 2),
    };
}

function snapshotEvent() {
    return `data: ${JSON.stringify(notifications)}\n\n`;
}

function saveAndBroadcast() {
    writeFileSync(HISTORY_FILE, JSON.stringify(notifications));
    for (const browser of browsers) {
        browser.write(snapshotEvent());
    }
}

function displayName(resource) {
    const name = resource?.name?.[0];
    return name?.text ?? ([name?.family, ...(name?.given ?? [])].filter(Boolean).join(" ") || null);
}

// 検査結果 → オーダー → 依頼した医師とたどり、患者もあわせて取得する
async function fetchRelated(id) {
    const query = new URLSearchParams([
        ["_id", id],
        ["_include", "Observation:subject"],
        ["_include", "Observation:based-on"],
        ["_include:iterate", "ServiceRequest:requester"],
    ]);
    const response = await fetch(`${FHIR_BASE_URL}/Observation?${query}`, {
        headers: { Accept: "application/fhir+json", "Cache-Control": "no-cache" },
        signal: AbortSignal.timeout(5000),
    });
    if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
    }

    const bundle = await response.json();
    const resources = new Map((bundle.entry ?? []).map(({ resource }) =>
        [`${resource.resourceType}/${resource.id}`, resource]));
    const observation = resources.get(`Observation/${id}`);
    const order = resources.get(observation?.basedOn?.[0]?.reference);
    return {
        patient: displayName(resources.get(observation?.subject?.reference)),
        practitioner: displayName(resources.get(order?.requester?.reference)),
    };
}

async function lookUpRelated(notification) {
    for (let attempt = 1; attempt <= LOOKUP_ATTEMPTS; attempt++) {
        try {
            Object.assign(notification, await fetchRelated(notification.id), { lookup: "done" });
            saveAndBroadcast();
            return;
        } catch (error) {
            console.error(`Observation/${notification.id} の患者と医師を取得できませんでした (${attempt} 回目): ${error.message}`);
            if (attempt < LOOKUP_ATTEMPTS) {
                await sleep(LOOKUP_INTERVAL_MS);
            }
        }
    }
    notification.lookup = "failed";
    saveAndBroadcast();
}

function receive(observation) {
    const known = notifications.find(({ id, versionId }) =>
        id === observation.id && versionId === observation.meta?.versionId);
    if (known) {
        known.count += 1;
        saveAndBroadcast();
        return;
    }
    const notification = toNotification(observation);
    notifications.unshift(notification);
    saveAndBroadcast();
    lookUpRelated(notification);
}

async function handleNotification(request, response) {
    const chunks = [];
    for await (const chunk of request) {
        chunks.push(chunk);
    }

    let observation;
    try {
        observation = parseFhirJson(Buffer.concat(chunks).toString("utf8"));
    } catch {
        response.writeHead(400).end();
        return;
    }
    if (observation?.resourceType !== "Observation") {
        response.writeHead(400).end();
        return;
    }

    console.log(`${request.method} ${request.url}`);
    console.log(`content-type: ${request.headers["content-type"]}`);
    console.log(JSON.stringify(observation, null, 2));

    receive(observation);
    // 本文に FHIR リソース以外を返すと、失敗とみなされて再送されるので空にする
    response.writeHead(200).end();
}

function handleEvents(request, response) {
    response.writeHead(200, {
        "Content-Type": "text/event-stream",
        "Cache-Control": "no-cache",
    });
    response.write(`retry: 2000\n${snapshotEvent()}`);
    browsers.add(response);
    request.on("close", () => browsers.delete(response));
}

const server = createServer(async (request, response) => {
    try {
        if (request.method === "PUT" && NOTIFICATION_PATH.test(request.url)) {
            await handleNotification(request, response);
        } else if (request.method === "GET" && request.url === "/") {
            response.writeHead(200, { "Content-Type": "text/html; charset=utf-8" }).end(indexHtml);
        } else if (request.method === "GET" && request.url === "/events") {
            handleEvents(request, response);
        } else {
            response.writeHead(404).end();
        }
    } catch (error) {
        console.error(error);
        if (!response.headersSent) {
            response.writeHead(500);
        }
        response.end();
    }
});

server.listen(PORT, () => console.log(`Listening on port ${PORT}`));

// 前回の停止時に取得が終わっていなかったものを取得し直す
notifications.filter(({ lookup }) => lookup !== "done").forEach(lookUpRelated);

// PID 1 で動くので、明示的に終了しないと docker stop に 10 秒かかる
process.on("SIGTERM", () => process.exit(0));
process.on("SIGINT", () => process.exit(0));
