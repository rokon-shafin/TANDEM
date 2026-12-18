const test = require("node:test");
const assert = require("node:assert/strict");
const { minutes, layout } = require("../../src/main/resources/static/js/planner-layout.js");

test("parses times and rejects invalid values", () => {
    assert.equal(minutes("09:30:30"), 570.5);
    assert.equal(minutes("24:00"), null);
    assert.equal(minutes(""), null);
});

test("lays out overlapping events and reuses lanes", () => {
    const result = layout([
        { key: 1, start: "09:00", end: "10:00" },
        { key: 2, start: "09:30", end: "10:30" },
        { key: 3, start: "10:00", end: "11:00" },
        { key: 4, start: "11:00", end: "12:00" }
    ]);
    assert.deepEqual(result.map(x => [x.key, x.lane, x.laneCount]), [[1,0,2],[2,1,2],[3,0,2],[4,0,1]]);
});

test("bounds late events and skips invalid entries", () => {
    const result = layout([{ key: 1, start: "23:50", end: "23:59" },
        { key: 2, start: "bad", end: "10:00" }]);
    assert.equal(result.length, 1);
    assert.equal(result[0].top + result[0].height, 1728);
});

const fs = require("node:fs");
const vm = require("node:vm");
const path = require("node:path");
const plannerScript = fs.readFileSync(path.join(__dirname, "../../src/main/resources/static/js/planner.js"), "utf8");
const plannerLayout = require("../../src/main/resources/static/js/planner-layout.js");

function runPage({ timeline = false, date = "1900-01-01", timezone = "UTC" } = {}) {
    const event = { dataset: { start: "09:00", end: "10:00", status: "PENDING", overdue: "true" },
        style: {}, classList: { toggle() {} } };
    const line = { hidden: false, style: {} };
    const start = { value: "", dispatchEvent() {} }, end = { value: "", dispatchEvent() {} };
    const button = { dataset: { hour: "23" }, addEventListener(_, callback) { this.click = callback; } };
    const elements = { plannerDate: { value: date }, plannerClock: {},
        startTime: start, endTime: end, activityDate: {} };
    if (timeline) {
        elements.timelineCanvas = { querySelectorAll: () => [event] };
        elements.nowLine = line;
    }
    const document = {
        getElementById: id => elements[id] || null,
        querySelector: selector => selector === "main" ? { dataset: { timezone } } : null,
        querySelectorAll: selector => selector === ".slot-add" ? [button] : []
    };
    vm.runInNewContext(plannerScript, { document, TandemPlannerLayout: plannerLayout,
        setInterval() {}, Event: class {} });
    return { event, line, start, end, button, clock: elements.plannerClock };
}

test("overview initializes without a timeline", () => {
    assert.doesNotThrow(() => runPage());
});

test("non-today timeline still positions events", () => {
    const page = runPage({ timeline: true });
    assert.equal(page.event.style.top, "648px");
    assert.equal(page.event.style.height, "72px");
    assert.equal(page.line.hidden, true);
});

test("last-hour quick add keeps the end after the start", () => {
    const page = runPage();
    page.button.click();
    assert.equal(page.start.value, "23:00");
    assert.equal(page.end.value, "23:59");
});

test("an unsupported time zone does not prevent planner controls from working", () => {
    const page = runPage({ timeline: true, timezone: "Unknown/Zone" });
    assert.match(page.clock.title, /UTC/);
    assert.ok(page.clock.textContent);
    page.button.click();
    assert.equal(page.start.value, "23:00");
});
