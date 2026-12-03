// Mirrors backend com.backend.dto.AchievementDto
export interface Achievement {
  apiName: string;
  name: string;
  description: string;
  iconUrl: string;
  iconGrayUrl: string;
  hidden: boolean;
  // Share of all Steam players who have it (0-100); null when Steam doesn't say.
  globalPercent: number | null;
}
