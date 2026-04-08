export type Tone = "success" | "danger" | "warning" | "active" | "muted";

const toneClassMap: Record<Tone, string> = {
  success: "toneSuccess",
  danger: "toneDanger",
  warning: "toneWarning",
  active: "toneActive",
  muted: "toneMuted"
};

export function badgeClasses(styles: Record<string, string>, tone: Tone) {
  return `${styles.badge} ${styles[toneClassMap[tone]]}`;
}
