-- REFERINTA - cod existent (cloud), transcris din poze (04.12). Ruleaza deja pe mediu: nu se modifica.
DROP TABLE IF EXISTS dnb_proxy_cache;


CREATE TABLE IF NOT EXISTS general_proxy_obs_cache
(
    request_hash  INT PRIMARY KEY,
    request_text  VARCHAR(100000),
    response_text VARCHAR(100000),
    created_by    VARCHAR(255),
    created_date  DATE,
    modified_by   VARCHAR(255),
    modified_date DATE
);
