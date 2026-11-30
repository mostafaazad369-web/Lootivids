CREATE TABLE media_items (
  id UUID PRIMARY KEY,
  kind VARCHAR(16) NOT NULL CHECK (kind IN ('movie', 'series')),
  title VARCHAR(200) NOT NULL,
  synopsis TEXT NOT NULL DEFAULT '',
  poster_url TEXT,
  backdrop_url TEXT,
  release_year SMALLINT CHECK (release_year BETWEEN 1888 AND 2200),
  published BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX media_items_catalog_idx ON media_items(published, kind, created_at DESC);
CREATE INDEX media_items_title_idx ON media_items USING GIN (to_tsvector('simple', title));

CREATE TABLE seasons (
  id UUID PRIMARY KEY,
  series_id UUID NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
  season_number SMALLINT NOT NULL CHECK (season_number > 0),
  title VARCHAR(200) NOT NULL DEFAULT '',
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE (series_id, season_number)
);

CREATE INDEX seasons_series_idx ON seasons(series_id, season_number);

CREATE TABLE episodes (
  id UUID PRIMARY KEY,
  season_id UUID NOT NULL REFERENCES seasons(id) ON DELETE CASCADE,
  episode_number SMALLINT NOT NULL CHECK (episode_number > 0),
  title VARCHAR(200) NOT NULL,
  synopsis TEXT NOT NULL DEFAULT '',
  duration_seconds INTEGER CHECK (duration_seconds IS NULL OR duration_seconds > 0),
  stream_url TEXT,
  published BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE (season_id, episode_number),
  CHECK (stream_url IS NULL OR stream_url ~ '^https://')
);

CREATE INDEX episodes_season_idx ON episodes(season_id, episode_number);
