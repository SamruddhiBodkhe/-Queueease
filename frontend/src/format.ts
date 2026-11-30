export function formatWait(seconds: number): string {
  if (seconds <= 0) return "Due now";
  const minutes = Math.max(1, Math.round(seconds / 60));
  if (minutes < 60) return `${minutes} min`;
  const hours = Math.floor(minutes / 60);
  const remainder = minutes % 60;
  return remainder ? `${hours} h ${remainder} min` : `${hours} h`;
}

export function formatClock(date: Date): string {
  return date.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
}

export function priorityLabel(level: string): string {
  if (level === "EMERGENCY") return "Emergency";
  if (level === "SENIOR") return "Priority";
  return "Standard";
}
