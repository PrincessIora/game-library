export type GoalType =
  | 'FINISH_GAME'
  | 'GAME_ACHIEVEMENTS'
  | 'FINISH_COUNT'
  | 'ACHIEVEMENT_COUNT';

export type GoalStatus = 'ACTIVE' | 'OVERDUE' | 'COMPLETED';

export interface Goal {
  id: number;
  type: GoalType;
  description: string;
  steamAppId: number | null;
  gameTitle: string | null;
  coverUrl: string | null;
  target: number;
  current: number;
  /** 0-100 */
  percent: number;
  progressLabel: string;
  status: GoalStatus;
  /** yyyy-MM-dd */
  deadline: string | null;
  /** Negative = overdue; null = no deadline. */
  daysLeft: number | null;
  createdAt: string;
  completedAt: string | null;
}

export interface GoalRequest {
  type: GoalType;
  steamAppId?: number | null;
  target?: number | null;
  deadline?: string | null;
}

/** Goal types that are about one game in the collection. */
export const GAME_GOAL_TYPES: GoalType[] = ['FINISH_GAME', 'GAME_ACHIEVEMENTS'];
