import nodemailer from "nodemailer";
import twilio from "twilio";
import Redis from "ioredis";

export interface SmsProvider {
  send(to: string, body: string): Promise<void>;
}

export interface EmailProvider {
  send(to: string, subject: string, body: string): Promise<void>;
}

export interface InAppProvider {
  send(tokenId: number, orgId: number, serviceId: number, message: string): Promise<void>;
}

export class ConsoleSmsProvider implements SmsProvider {
  async send(to: string, body: string): Promise<void> {
    console.log(JSON.stringify({ provider: "mock-sms", to, body }));
  }
}

export class TwilioSmsProvider implements SmsProvider {
  constructor(private readonly client: twilio.Twilio, private readonly from: string) {}

  async send(to: string, body: string): Promise<void> {
    await this.client.messages.create({ to, from: this.from, body });
  }
}

export class ConsoleEmailProvider implements EmailProvider {
  async send(to: string, subject: string, body: string): Promise<void> {
    console.log(JSON.stringify({ provider: "mock-email", to, subject, body }));
  }
}

export class SmtpEmailProvider implements EmailProvider {
  constructor(private readonly transport: nodemailer.Transporter, private readonly from: string) {}

  async send(to: string, subject: string, body: string): Promise<void> {
    await this.transport.sendMail({ from: this.from, to, subject, text: body });
  }
}

export class RedisInAppProvider implements InAppProvider {
  constructor(private readonly redis: Redis) {}

  async send(tokenId: number, orgId: number, serviceId: number, message: string): Promise<void> {
    await this.publish("IN_APP_ALERT", tokenId, orgId, serviceId, null, message);
  }

  async delivered(tokenId: number, orgId: number, serviceId: number, channel: string, message: string): Promise<void> {
    await this.publish("NOTIFICATION_SENT", tokenId, orgId, serviceId, channel, message);
  }

  private async publish(
    event: string,
    tokenId: number,
    orgId: number,
    serviceId: number,
    channel: string | null,
    message: string
  ): Promise<void> {
    await this.redis.publish("queue.events", JSON.stringify({
      event,
      orgId,
      serviceId,
      tokenId,
      channel,
      message,
      occurredAt: new Date().toISOString(),
    }));
  }
}

export function smsProvider(): SmsProvider {
  const sid = process.env.TWILIO_ACCOUNT_SID;
  const token = process.env.TWILIO_AUTH_TOKEN;
  const from = process.env.TWILIO_FROM;
  if (sid && token && from) {
    return new TwilioSmsProvider(twilio(sid, token), from);
  }
  return new ConsoleSmsProvider();
}

export function emailProvider(): EmailProvider {
  const host = process.env.SMTP_HOST;
  if (!host) return new ConsoleEmailProvider();
  const transport = nodemailer.createTransport({
    host,
    port: Number(process.env.SMTP_PORT ?? 587),
    secure: process.env.SMTP_SECURE === "true",
    auth: process.env.SMTP_USER
      ? { user: process.env.SMTP_USER, pass: process.env.SMTP_PASS ?? "" }
      : undefined,
  });
  return new SmtpEmailProvider(transport, process.env.SMTP_FROM ?? "queue@localhost");
}
