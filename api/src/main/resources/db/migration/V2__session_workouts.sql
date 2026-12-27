-- A session has an ordered list of workouts, shown to the client in that order.
-- The workouts themselves live in Couchbase (training content), so workout_id is a plain UUID
-- reference; this table owns the ORDER. position starts at 1. The primary key is deferrable so a
-- reorder (for example swapping positions 1 and 2) can be done in one transaction without a
-- temporary clash. Deleting a session deletes its list.
CREATE TABLE session_workout (
  session_id  UUID        NOT NULL,
  position    INTEGER     NOT NULL,
  tenant_id   UUID        NOT NULL REFERENCES tenant (id),
  workout_id  UUID        NOT NULL,
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT session_workout_pk PRIMARY KEY (session_id, position) DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT session_workout_session_fk FOREIGN KEY (session_id, tenant_id)
    REFERENCES training_session (id, tenant_id) ON DELETE CASCADE,
  CONSTRAINT session_workout_position_valid CHECK (position >= 1)
);
CREATE INDEX session_workout_tenant_idx ON session_workout (tenant_id, session_id);
