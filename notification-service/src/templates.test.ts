import { renderTemplate, shouldRetry } from "./templates";

describe("templates", () => {
  it("renders the four customer messages", () => {
    expect(renderTemplate("ALMOST_DUE", { displayCode: "A-023", serviceName: "General Medicine", peopleAhead: 3 }).body)
      .toContain("3 ahead");
    expect(renderTemplate("TOKEN_CALLED", { displayCode: "A-023", counterName: "Counter 1" }).body)
      .toContain("Counter 1");
    expect(renderTemplate("CANCELLED", { displayCode: "A-023", serviceName: "Pharmacy" }).body)
      .toContain("cancelled");
    expect(renderTemplate("NO_SHOW", { displayCode: "B-002", serviceName: "Laboratory" }).body)
      .toContain("no-show");
  });

  it("retries until the final attempt", () => {
    expect(shouldRetry(1, 5)).toBe(true);
    expect(shouldRetry(4, 5)).toBe(true);
    expect(shouldRetry(5, 5)).toBe(false);
  });
});
