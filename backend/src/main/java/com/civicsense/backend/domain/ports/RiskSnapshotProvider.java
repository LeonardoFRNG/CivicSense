package com.civicsense.backend.domain.ports;

import com.civicsense.backend.domain.model.RiskSnapshot;

public interface RiskSnapshotProvider {
    RiskSnapshot snapshot();

    String dataSource();
}
