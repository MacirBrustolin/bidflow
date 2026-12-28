CREATE USER conduktor WITH PASSWORD 'conduktor-password';

CREATE DATABASE conduktor
  OWNER conduktor;

GRANT ALL PRIVILEGES ON DATABASE conduktor TO conduktor;
