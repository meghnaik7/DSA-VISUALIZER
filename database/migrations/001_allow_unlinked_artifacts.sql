-- Free-text visualization requests are cached without a catalogue algorithm or problem,
-- so an artifact may now have neither algorithm_id nor problem_id.
ALTER TABLE algorithm_artifacts DROP CONSTRAINT IF EXISTS chk_artifact_owner;
