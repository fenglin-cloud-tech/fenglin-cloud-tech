-- 打卡定位信息：地点文本与定位来源（GPS/MANUAL），与前端打卡入参对齐。
-- 经纬度沿用 V5 的 latitude/longitude，地点用于定位失败时的手工选择。

ALTER TABLE att_clock_record ADD COLUMN location VARCHAR(128);
ALTER TABLE att_clock_record ADD COLUMN location_source VARCHAR(16);
