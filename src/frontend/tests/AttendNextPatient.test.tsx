import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { WaitingTicket } from "../src/api/tickets";
import AttendNextPatient from "../src/components/AttendNextPatient";
import i18n from "../src/i18n";

const ATTENDED: WaitingTicket = {
  ticketDate: "2026-11-12",
  ticketNumber: "T2-001",
  patientId: "P-1005",
  level: 2,
  position: 1,
  arrivalTime: "2026-11-12T15:10:00Z",
};

function response(status: number, body: unknown): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: () =>
      status === 204
        ? Promise.reject(new SyntaxError("empty body"))
        : Promise.resolve(body),
  } as Response;
}

function callNextPatient() {
  fireEvent.click(
    screen.getByRole("button", { name: i18n.t("tickets.next.submit") }),
  );
}

describe("AttendNextPatient", () => {
  beforeEach(() => {
    vi.unstubAllGlobals();
  });

  afterEach(() => {
    cleanup();
  });

  it("attends the next patient and tells the page to refresh the queue", async () => {
    const fetchMock = vi.fn(() => Promise.resolve(response(200, ATTENDED)));
    vi.stubGlobal("fetch", fetchMock);
    const onAttended = vi.fn();
    render(<AttendNextPatient onAttended={onAttended} />);

    callNextPatient();

    expect(await screen.findByRole("status")).toHaveTextContent(
      i18n.t("tickets.next.attended", {
        ticketNumber: "T2-001",
        patientId: "P-1005",
        level: 2,
      }),
    );
    expect(fetchMock).toHaveBeenCalledWith("/api/tickets/next", {
      method: "POST",
    });
    expect(onAttended).toHaveBeenCalledTimes(1);
  });

  it("says so when the queue is empty", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(() => Promise.resolve(response(204, null))),
    );
    render(<AttendNextPatient onAttended={vi.fn()} />);

    callNextPatient();

    expect(await screen.findByRole("status")).toHaveTextContent(
      i18n.t("tickets.next.empty"),
    );
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });

  it("shows the Spanish message when the server cannot be reached", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(() => Promise.reject(new TypeError("network"))),
    );
    render(<AttendNextPatient onAttended={vi.fn()} />);

    callNextPatient();

    expect(await screen.findByRole("alert")).toHaveTextContent(
      i18n.t("errors.CONNECTION_ERROR"),
    );
  });

  it("disables the button while the call is running", async () => {
    let answer: (value: Response) => void = () => undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(() => new Promise<Response>((resolve) => (answer = resolve))),
    );
    render(<AttendNextPatient onAttended={vi.fn()} />);

    callNextPatient();

    expect(
      screen.getByRole("button", { name: i18n.t("tickets.next.submitting") }),
    ).toBeDisabled();
    answer(response(200, ATTENDED));
    expect(
      await screen.findByRole("button", {
        name: i18n.t("tickets.next.submit"),
      }),
    ).toBeEnabled();
  });
});
