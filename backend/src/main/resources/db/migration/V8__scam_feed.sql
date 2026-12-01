-- "Lướt tin": articles, videos and reels about new scams, collected each day by the research agent (and seeded from
-- the sources of the team's cards). Only links and short metadata are kept, never the content itself.
-- Articles from the allow-listed official and press sites go LIVE; videos wait as PENDING until a team member approves.
CREATE TABLE scam_feed_items (
  id           UUID PRIMARY KEY,
  kind         VARCHAR(10)  NOT NULL,
  title        VARCHAR(300) NOT NULL,
  hook         VARCHAR(400),
  url          VARCHAR(1000) NOT NULL,
  host         VARCHAR(200) NOT NULL,
  source_name  VARCHAR(200) NOT NULL,
  thumbnail    VARCHAR(1000),
  embed_url    VARCHAR(1000),
  published_on DATE,
  card_id      VARCHAR(80),
  status       VARCHAR(10)  NOT NULL,
  found_by     VARCHAR(20)  NOT NULL,
  found_at     TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE UNIQUE INDEX ux_scam_feed_url ON scam_feed_items(url);
CREATE INDEX ix_scam_feed_status ON scam_feed_items(status, found_at);
