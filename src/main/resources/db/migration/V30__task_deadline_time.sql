-- Optional due time for tasks (null = date only / all day).
alter table tasks add column if not exists deadline_time time;
