-- Each research run keeps a step-by-step trace (JSON): what the agent thought, which tools it called with what
-- (web search queries, code filtering, the save call), what came back, and what code did next (filter, drafts, feed).
-- It holds search results and titles only, never user data. Shown to the team in the admin "Nghiên cứu" tab.
ALTER TABLE research_runs ADD COLUMN trace VARCHAR(200000);
