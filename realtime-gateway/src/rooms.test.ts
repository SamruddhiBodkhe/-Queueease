import { isPublicRoom, isTokenRoom, roomsForEvent } from "./rooms";

describe("rooms", () => {
  it("allows public display and queue rooms", () => {
    expect(isPublicRoom("display:1")).toBe(true);
    expect(isPublicRoom("queue:12")).toBe(true);
    expect(isPublicRoom("token:4")).toBe(false);
    expect(isPublicRoom("display:abc")).toBe(false);
  });

  it("recognises a token room", () => {
    expect(isTokenRoom("token:42")).toBe(true);
    expect(isTokenRoom("queue:42")).toBe(false);
  });

  it("fans an event out to the live rooms", () => {
    expect(roomsForEvent({ orgId: 1, serviceId: 2, tokenId: 9 })).toEqual([
      "queue:2",
      "display:1",
      "token:9",
    ]);
  });
});
