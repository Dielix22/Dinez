import { cleanup, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import i18n from "../src/i18n";
import HelloWorldPage from "../src/pages/HelloWorldPage";

function renderPage() {
  render(
    <MemoryRouter>
      <HelloWorldPage />
    </MemoryRouter>,
  );
}

describe("HelloWorldPage", () => {
  afterEach(cleanup);

  it("shows the hello world message", () => {
    renderPage();

    expect(
      screen.getByRole("heading", { name: i18n.t("helloWorld") }),
    ).toBeInTheDocument();
  });

  it("links to the tickets page", () => {
    renderPage();

    expect(
      screen.getByRole("link", { name: i18n.t("home.goToTickets") }),
    ).toHaveAttribute("href", "/tickets");
  });
});
