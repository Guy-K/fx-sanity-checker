/** The value a `datetime-local` input shows for this moment, to the second. */
export function localDateTime(date: Date): string {
  const [year, ...others] = [
    date.getFullYear(),
    date.getMonth() + 1,
    date.getDate(),
    date.getHours(),
    date.getMinutes(),
    date.getSeconds(),
  ];
  const [month, day, hours, minutes, seconds] = others.map((part) => String(part).padStart(2, "0"));
  return `${year}-${month}-${day}T${hours}:${minutes}:${seconds}`;
}
