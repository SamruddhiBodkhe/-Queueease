export interface TemplateData {
  type?: string;
  displayCode?: string;
  serviceName?: string;
  counterName?: string | null;
  peopleAhead?: number | null;
  message?: string;
}

export function renderTemplate(type: string, data: TemplateData): { subject: string; body: string } {
  const code = data.displayCode ?? "your token";
  const service = data.serviceName ?? "the service";
  const counter = data.counterName ? ` at ${data.counterName}` : "";
  switch (type) {
    case "ALMOST_DUE":
      return {
        subject: `${code} is almost due`,
        body: `${code} for ${service} is ${data.peopleAhead ?? "a few"} ahead of you. Please start making your way over.`,
      };
    case "TOKEN_CALLED":
      return {
        subject: `${code} is being called`,
        body: `${code} is being called${counter}. Please proceed to the counter.`,
      };
    case "CANCELLED":
      return {
        subject: `${code} was cancelled`,
        body: `${code} for ${service} has been cancelled.`,
      };
    case "NO_SHOW":
      return {
        subject: `${code} was marked as a no-show`,
        body: `${code} for ${service} was marked as a no-show after repeated calls. Take a new token if you still need to be seen.`,
      };
    case "APPOINTMENT_BOOKED":
      return {
        subject: `Appointment confirmed for ${service}`,
        body: data.message ?? `Your appointment for ${service} is booked.`,
      };
    case "TOKEN_BOOKED":
      return {
        subject: `${code} is booked`,
        body: `${code} for ${service} is booked. We will email you again when you are close to the counter and when you are called.`,
      };
    default:
      return {
        subject: `Update for ${code}`,
        body: data.message ?? `There is an update for ${code}.`,
      };
  }
}

export function shouldRetry(attemptsMade: number, maxAttempts: number): boolean {
  return attemptsMade < maxAttempts;
}
