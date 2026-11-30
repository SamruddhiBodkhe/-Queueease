import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { ReconnectBanner } from "./ui";

describe("ReconnectBanner", () => {
  it("tells the visitor the live connection is coming back", () => {
    render(<ReconnectBanner status="reconnecting" />);
    expect(screen.getByRole("status")).toHaveTextContent(/Reconnecting/i);
  });

  it("stays quiet once the socket is live", () => {
    const { container } = render(<ReconnectBanner status="live" />);
    expect(container).toBeEmptyDOMElement();
  });
});
