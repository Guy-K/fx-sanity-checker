import type { FieldControl } from "./Field";
import { currencyName } from "./format";

interface CurrencySelectProps {
  control: FieldControl;
  currencies: readonly string[];
  value: string;
  onChange: (code: string) => void;
}

export function CurrencySelect({ control, currencies, value, onChange }: CurrencySelectProps) {
  return (
    <select {...control} value={value} onChange={(event) => onChange(event.target.value)}>
      {currencies.map((code) => (
        <option key={code} value={code}>
          {optionText(code)}
        </option>
      ))}
    </select>
  );
}

/** A code from the address may have no name. */
function optionText(code: string): string {
  const name = currencyName(code);
  return name === code ? code : `${code} – ${name}`;
}
