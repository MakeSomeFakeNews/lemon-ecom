-- 定时任务：多个实例同时运行时互斥
ALTER TABLE sys_job ADD COLUMN lock_owner VARCHAR(64) DEFAULT NULL COMMENT '正在执行的实例';
ALTER TABLE sys_job ADD COLUMN lock_until DATETIME DEFAULT NULL COMMENT '执行锁的到期时间，执行中定期续期';
