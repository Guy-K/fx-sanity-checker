/** The values a `date` and a `time` input show for this moment, to the minute. */
export function localDateTime(date: Date): { day: string; time: string } {
  const [year, ...others] = [
    date.getFullYear(),
    date.getMonth() + 1,
    date.getDate(),
    date.getHours(),
    date.getMinutes(),
  ];
  const [month, day, hours, minutes] = others.map((part) => String(part).padStart(2, "0"));
  return { day: `${year}-${month}-${day}`, time: `${hours}:${minutes}` };
}
