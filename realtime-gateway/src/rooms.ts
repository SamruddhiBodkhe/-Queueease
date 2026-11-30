export function isPublicRoom(room: string): boolean {
  return /^display:\d+$/.test(room) || /^queue:\d+$/.test(room);
}

export function isTokenRoom(room: string): boolean {
  return /^token:\d+$/.test(room);
}

export function roomsForEvent(event: {
  orgId?: number | null;
  serviceId?: number | null;
  tokenId?: number | null;
}): string[] {
  const rooms: string[] = [];
  if (event.serviceId) rooms.push(`queue:${event.serviceId}`);
  if (event.orgId) rooms.push(`display:${event.orgId}`);
  if (event.tokenId) rooms.push(`token:${event.tokenId}`);
  return rooms;
}
