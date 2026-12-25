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
          {code} – {currencyName(code)}
        </option>
      ))}
    </select>
  );
}
