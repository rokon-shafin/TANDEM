const test = require("node:test");
const assert = require("node:assert/strict");
const { formatClock, clockState } = require("../../src/main/resources/static/js/focus.js");

test("formats long focus sessions with hours", () => {
    assert.equal(formatClock(59), "00:59");
    assert.equal(formatClock(3600), "01:00:00");
    assert.equal(formatClock(14400), "04:00:00");
    assert.equal(formatClock(-5), "00:00");
});

test("paused sessions retain their time and never submit", () => {
    assert.deepEqual(clockState(0, 1500, false, 300000, 60, 9990000),
        { display: "21:00", percent: 16, due: false });
    assert.equal(clockState(0, 60, false, 60000, 0, 90000).due, false);
});

test("countdowns complete and stopwatches keep counting", () => {
    assert.deepEqual(clockState(0, 60, false, null, 0, 61000),
        { display: "00:00", percent: 100, due: true });
    assert.deepEqual(clockState(0, 0, true, null, 0, 3661000),
        { display: "01:01:01", percent: 0, due: false });
});
