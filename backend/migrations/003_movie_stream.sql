ALTER TABLE media_items
  ADD COLUMN stream_url TEXT,
  ADD CONSTRAINT media_items_stream_https CHECK (stream_url IS NULL OR stream_url ~ '^https://');
