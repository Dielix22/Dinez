// Type-checks translation keys and interpolation values against the Spanish texts.
import "i18next";
import type { resources } from "./index";

declare module "i18next" {
  interface CustomTypeOptions {
    defaultNS: "translation";
    resources: (typeof resources)["es"];
  }
}
