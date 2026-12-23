CREATE TABLE captures (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text        text        NOT NULL,
    source      text        NOT NULL,
    received_at timestamptz NOT NULL DEFAULT now()
);
