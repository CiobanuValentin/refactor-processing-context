-- REFERINTA - cod existent (cloud, ratproxy, resources/db.changelog/migrations), transcris din poze.
-- Numele fisierelor nu se vedeau intreg (primul incepe cu 20260320-001-rat-create_schema_ar...). Neschimbate.

-- create schema
CREATE TABLE IF NOT EXISTS application_request
(
    business_key     INT PRIMARY KEY,
    application_json VARCHAR(100000),
    status           VARCHAR(255),
    created_by       VARCHAR(255),
    created_date     DATE,
    modified_by      VARCHAR(255),
    modified_date    DATE
);


CREATE TABLE IF NOT EXISTS check_loan_compliance
(
    id                 INT PRIMARY KEY,
    flow_id            VARCHAR(255),
    creation           TIMESTAMP WITH TIME ZONE,
    business_key       VARCHAR(255),
    request_loan_json  VARCHAR(100000),
    rat_response       BOOLEAN,
    error_handler_json VARCHAR(100000)
);


CREATE TABLE IF NOT EXISTS check_loan_sanction
(
    id                 INT PRIMARY KEY,
    flow_id            VARCHAR(255),
    creation           TIMESTAMP WITH TIME ZONE,
    business_key       VARCHAR(255),
    request_loan_json  VARCHAR(100000),
    rat_response       BOOLEAN,
    error_handler_json VARCHAR(100000)
);

-- sequences
CREATE SEQUENCE IF NOT EXISTS check_loan_compliance_seq
    MINVALUE 1
    START WITH 50
    INCREMENT BY 50;

CREATE SEQUENCE IF NOT EXISTS check_loan_sanction_seq
    MINVALUE 1
    START WITH 50
    INCREMENT BY 50;

-- business key bigint
ALTER TABLE application_request
    ALTER COLUMN business_key TYPE BIGINT;
