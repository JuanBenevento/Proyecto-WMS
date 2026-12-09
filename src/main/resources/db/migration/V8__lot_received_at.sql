-- warehouse-hu-location Fase 4 (S7): received_at en lotes para ordenamiento FIFO real
ALTER TABLE inventory_lots ADD COLUMN received_at TIMESTAMP;

COMMENT ON COLUMN inventory_lots.received_at IS 'Fecha y hora real de recepción del lote (usada para ordenamiento FIFO)';
