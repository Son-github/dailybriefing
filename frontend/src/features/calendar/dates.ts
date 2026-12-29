// 서울 자정은 UTC로 변환하면 전날이 되므로 YYYY-MM-DD 형식 유지
export function seoulToday(now = new Date()) {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Seoul",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(now);
  return ["year", "month", "day"]
    .map((type) => parts.find((p) => p.type === type)!.value)
    .join("-");
}
export function dayLabel(days: number) {
  return days === 0 ? "D-Day" : days > 0 ? `D-${days}` : `D+${Math.abs(days)}`;
}
export function dateLabel(date: string) {
  const [y, m, d] = date.split("-").map(Number);
  return `${y}년 ${m}월 ${d}일`;
}
export function monthRange(month: string) {
  const [year, value] = month.split("-").map(Number);
  return {
    from: `${month}-01`,
    to: `${month}-${new Date(year, value, 0).getDate()}`,
  };
}
export function shiftMonth(month: string, delta: number) {
  const [year, value] = month.split("-").map(Number);
  const d = new Date(year, value - 1 + delta, 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;
}

export function validDate(value: string | null): value is string {
  if (!value || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const [year, month, day] = value.split("-").map(Number);
  const parsed = new Date(year, month - 1, day);
  return (
    year >= 1900 &&
    year <= 2200 &&
    parsed.getFullYear() === year &&
    parsed.getMonth() === month - 1 &&
    parsed.getDate() === day
  );
}
