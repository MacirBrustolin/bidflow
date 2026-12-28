CREATE USER auction WITH PASSWORD 'auction-password';
CREATE DATABASE auction OWNER auction;
GRANT ALL PRIVILEGES ON DATABASE auction TO auction;

CREATE USER bid WITH PASSWORD 'bid-password';
CREATE DATABASE bid OWNER bid;
GRANT ALL PRIVILEGES ON DATABASE bid TO bid;

CREATE USER notification WITH PASSWORD 'notification-password';
CREATE DATABASE notification OWNER notification;
GRANT ALL PRIVILEGES ON DATABASE notification TO notification;

CREATE USER payment WITH PASSWORD 'payment-password';
CREATE DATABASE payment OWNER payment;
GRANT ALL PRIVILEGES ON DATABASE payment TO payment;
