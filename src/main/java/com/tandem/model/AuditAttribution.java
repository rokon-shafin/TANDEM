package com.tandem.model;

import jakarta.persistence.Embeddable;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Embeddable
public class AuditAttribution {
    @ManyToOne
    @JoinColumn(name = "created_by")
    private UserAccount createdBy;

    @ManyToOne
    @JoinColumn(name = "updated_by")
    private UserAccount updatedBy;

    public UserAccount getCreatedBy() { return createdBy; }
    public void setCreatedBy(UserAccount createdBy) { this.createdBy = createdBy; }
    public UserAccount getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(UserAccount updatedBy) { this.updatedBy = updatedBy; }
}
