export const IS_JUDGE_MODE = import.meta.env.VITE_APP_MODE === "judge";
export const APP_MODE = IS_JUDGE_MODE ? "judge" : (import.meta.env.VITE_APP_MODE || "development");
