// Mirrors backend com.backend.dto.UserAchievementResponse
export interface UserAchievementProgress {
  apiName: string;
  completed: boolean;
  completedAt: string | null;
  // Imported from the user's Steam unlocks rather than marked by hand.
  fromSteam: boolean;
}

export interface UserAchievementRequest {
  apiName: string;
  completed: boolean;
}
