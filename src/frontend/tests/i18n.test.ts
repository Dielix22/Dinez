import { describe, expect, it } from "vitest";
import i18n, { errorMessage } from "../src/i18n";

describe("i18n", () => {
  it("shows the Spanish texts", () => {
    expect(i18n.language).toBe("es");
    expect(i18n.t("helloWorld")).toBe("¡Hola mundo!");
  });

  it("fills in the values of a message", () => {
    expect(
      i18n.t("tickets.assigned", { ticketNumber: "T3-015", position: 2 }),
    ).toBe("Turno asignado: T3-015. Posición 2 en la cola de su nivel.");
  });

  it("maps a known back-end error code to its message", () => {
    expect(errorMessage("PACIENTE_DUPLICADO")).toBe(
      "Este paciente ya tiene un turno en espera. No se asignó un segundo turno.",
    );
  });

  it("falls back to the unexpected error for an unknown code", () => {
    expect(errorMessage("SOMETHING_ELSE")).toBe(
      "Ocurrió un error inesperado. Intenta de nuevo.",
    );
  });
});
