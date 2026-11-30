import { describe, expect, it } from "vitest";
import { formatWait, priorityLabel } from "./format";

describe("formatWait", () => {
  it("describes a short wait in minutes", () => {
    expect(formatWait(0)).toBe("Due now");
    expect(formatWait(90)).toBe("2 min");
    expect(formatWait(3600)).toBe("1 h");
    expect(formatWait(5400)).toBe("1 h 30 min");
  });
});

describe("priorityLabel", () => {
  it("names the queue bands", () => {
    expect(priorityLabel("EMERGENCY")).toBe("Emergency");
    expect(priorityLabel("SENIOR")).toBe("Priority");
    expect(priorityLabel("NORMAL")).toBe("Standard");
  });
});
