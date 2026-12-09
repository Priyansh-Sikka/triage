export type CategorySlice = {
  category: string;
  count: number;
};

export type Metrics = {
  totalIngested: number;
  analyzed: number;
  actioned: number;
  failed: number;
  cacheHits: number;
  cacheHitRate: number;
  analysisSuccessRate: number;
  averageUrgency: number;
  actionsSucceeded: number;
  actionsFailed: number;
  categories: CategorySlice[];
};

export type IngestionStatus = "RECEIVED" | "ANALYZED" | "ACTIONED" | "FAILED";

export type RecentItem = {
  id: string;
  source: string | null;
  status: IngestionStatus;
  createdAt: string;
  urgencyScore: number | null;
  category: string | null;
  summary: string | null;
  fromCache: boolean | null;
};
