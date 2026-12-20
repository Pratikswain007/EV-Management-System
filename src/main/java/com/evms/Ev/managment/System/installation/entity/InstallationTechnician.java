package com.evms.Ev.managment.System.installation.entity;

import com.evms.Ev.managment.System.common.entity.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "installation_technicians")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InstallationTechnician extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "technician_id")
    private Long technicianId;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "employee_code", nullable = false, length = 40)
    private String employeeCode;

    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    @Column(nullable = false)
    private boolean active = true;

    public InstallationTechnician(long companyId, String employeeCode, String displayName) {
        this.companyId = companyId;
        this.employeeCode = employeeCode;
        this.displayName = displayName;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
