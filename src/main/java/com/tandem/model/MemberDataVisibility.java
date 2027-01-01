package com.tandem.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "member_data_visibility", uniqueConstraints = @UniqueConstraint(columnNames = {"owner_id", "viewer_id", "module"}))
public class MemberDataVisibility {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "owner_id", nullable = false) private UserAccount owner;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "viewer_id", nullable = false) private UserAccount viewer;
    @Column(nullable = false, length = 32) private String module;
    @Column(name = "can_view", nullable = false) private boolean canView;
    @Column(name = "can_create", nullable = false) private boolean canCreate;
    @Column(name = "can_edit", nullable = false) private boolean canEdit;
    @Column(name = "can_delete", nullable = false) private boolean canDelete;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt = Instant.now();
    protected MemberDataVisibility() {}
    public MemberDataVisibility(UserAccount owner, UserAccount viewer, String module, boolean canView) { this.owner=owner; this.viewer=viewer; this.module=module; this.canView=canView; }
    @PreUpdate void touch() { updatedAt=Instant.now(); }
    public Long getId(){return id;} public UserAccount getOwner(){return owner;} public UserAccount getViewer(){return viewer;} public String getModule(){return module;} public boolean isCanView(){return canView;} public boolean isCanCreate(){return canCreate;} public boolean isCanEdit(){return canEdit;} public boolean isCanDelete(){return canDelete;}
    public void setCanView(boolean value){canView=value;}
    public void setPermissions(boolean view, boolean create, boolean edit, boolean delete){canView=view;canCreate=create;canEdit=edit;canDelete=delete;}
}
