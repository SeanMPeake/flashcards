-- Database setup: one schema and one login per service.
-- Each login owns its own schema and has no rights on any other.
-- Postgres runs this file only when the database is first created.

-- User service
CREATE ROLE user_svc LOGIN PASSWORD 'user_svc';   -- local development only
CREATE SCHEMA users AUTHORIZATION user_svc;

-- Deck service
CREATE ROLE content_svc LOGIN PASSWORD 'content_svc';   -- local development only
CREATE SCHEMA content AUTHORIZATION content_svc;

-- Review Insights service
CREATE ROLE insights_svc LOGIN PASSWORD 'insights_svc';   -- local development only
CREATE SCHEMA insights AUTHORIZATION insights_svc;

-- Analytics service
CREATE ROLE analytics_svc LOGIN PASSWORD 'analytics_svc';   -- local development only
CREATE SCHEMA analytics AUTHORIZATION analytics_svc;
