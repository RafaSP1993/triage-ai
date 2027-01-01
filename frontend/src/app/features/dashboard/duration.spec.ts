import { durationOf } from './duration';

describe('durationOf', () => {
  it.each([
    [0, 'less than a minute'],
    [59, 'less than a minute'],
    [60, '1 minute'],
    [3600, '1 hour'],
    [7_380, '2 hours 3 minutes'],
    [86_400 + 59, '1 day'],
    [86_400 + 120, '1 day'],
    [3 * 86_400 + 4 * 3600 + 120, '3 days 4 hours'],
    [1200 * 86_400, '1,200 days'],
  ])('writes %i seconds as "%s"', (seconds, text) => {
    expect(durationOf(seconds)).toBe(text);
  });
});
