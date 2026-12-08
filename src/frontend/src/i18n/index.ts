// User-facing text is Spanish and lives in locales/ (docs/dev/03_coding_conventions.md §2).
// i18next loads it; components read it with the useTranslation hook of react-i18next.
import i18n from "i18next";
import { initReactI18next } from "react-i18next";
import es from "./locales/es.json";

export const DEFAULT_LANGUAGE = "es";

/** Locale used to format dates and numbers shown to the user. */
export const DATE_LOCALE = "es-CO";

export const resources = {
  es: { translation: es },
} as const;

void i18n.use(initReactI18next).init({
  resources,
  lng: DEFAULT_LANGUAGE,
  fallbackLng: DEFAULT_LANGUAGE,
  supportedLngs: [DEFAULT_LANGUAGE],
  // The texts are bundled, so they are ready before the first render.
  initAsync: false,
  // React already escapes what it renders.
  interpolation: { escapeValue: false },
});

type ErrorCode = keyof typeof es.errors;

function isKnownError(code: string): code is ErrorCode {
  return Object.hasOwn(es.errors, code);
}

/** Maps a stable back-end error code to the text shown to the user. */
export function errorMessage(code: string): string {
  return i18n.t(`errors.${isKnownError(code) ? code : "UNEXPECTED_ERROR"}`);
}

export default i18n;
