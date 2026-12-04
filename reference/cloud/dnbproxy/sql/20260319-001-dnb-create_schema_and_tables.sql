-- REFERINTA - cod existent (cloud), transcris din poze (04.12). Ruleaza deja pe mediu: nu se modifica.
CREATE SCHEMA IF NOT EXISTS dnbproxy;


CREATE TABLE IF NOT EXISTS dnbproxy.application_request
(
    business_key     INT PRIMARY KEY,
    application_json VARCHAR(100000),
    status           VARCHAR(255),
    created_by       VARCHAR(255),
    created_date     DATE,
    modified_by      VARCHAR(255),
    modified_date    DATE
);


CREATE TABLE IF NOT EXISTS dnbproxy.company_check
(
    id                   INT PRIMARY KEY,
    flow_id              VARCHAR(255),
    creation             TIMESTAMP WITH TIME ZONE,
    business_key         VARCHAR(255),
    request_company_json VARCHAR(100000),
    response_root_json   VARCHAR(100000),
    error_handler_json   VARCHAR(100000)
);


CREATE TABLE IF NOT EXISTS dnbproxy.company_event
(
    id                   INT PRIMARY KEY,
    flow_id              VARCHAR(255),
    creation             TIMESTAMP WITH TIME ZONE,
    business_key         VARCHAR(255),
    request_company_json VARCHAR(100000),
    response_root_json   VARCHAR(100000),
    error_handler_json   VARCHAR(100000)
);


CREATE TABLE IF NOT EXISTS dnbproxy.dnb_proxy_cache
(
    request_hash  INT PRIMARY KEY,
    request_text  VARCHAR(100000),
    response_text VARCHAR(100000),
    created_by    VARCHAR(255),
    created_date  DATE,
    modified_by   VARCHAR(255),
    modified_date DATE
);
