const UNITS = [
  { name: 'day', seconds: 86_400 },
  { name: 'hour', seconds: 3600 },
  { name: 'minute', seconds: 60 },
];

/** Writes a time with its largest unit and the next one, for example "3 days 4 hours". */
export function durationOf(seconds: number): string {
  const first = UNITS.findIndex((unit) => seconds >= unit.seconds);
  if (first === -1) {
    return 'less than a minute';
  }
  let rest = seconds;
  const parts: string[] = [];
  for (const unit of UNITS.slice(first, first + 2)) {
    const amount = Math.floor(rest / unit.seconds);
    rest -= amount * unit.seconds;
    if (amount > 0) {
      parts.push(`${amount.toLocaleString('en')} ${unit.name}${amount === 1 ? '' : 's'}`);
    }
  }
  return parts.join(' ');
}
