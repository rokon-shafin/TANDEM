create table reminder_watermarks (
    job_name varchar(40) primary key,
    processed_through timestamptz not null
);
