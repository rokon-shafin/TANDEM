package com.tandem.service;

import com.tandem.model.MemberDataVisibility;
import com.tandem.model.UserAccount;
import com.tandem.repository.MemberDataVisibilityRepository;
import com.tandem.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class MemberDataVisibilityService {
    public static final List<String> MODULES = List.of("TASKS", "GOALS", "PLANNER", "ROUTINE", "JOURNAL", "HABITS", "FOCUS", "TIME_TRACKING", "LEARNING", "KNOWLEDGE", "CHALLENGES", "WEEKLY_PLAN", "DAILY_REVIEW", "ACHIEVEMENTS");
    private final MemberDataVisibilityRepository permissions;
    private final UserAccountRepository users;
    public MemberDataVisibilityService(MemberDataVisibilityRepository permissions, UserAccountRepository users) { this.permissions=permissions; this.users=users; }
    @Transactional(readOnly=true)
    public boolean mayView(UserAccount owner, UserAccount viewer, String module, boolean legacyVisible) {
        if (viewer.getRole()==UserAccount.Role.MASTER_ADMIN || owner.getId().equals(viewer.getId())) return true;
        // An explicit Admin rule is the module-level source of truth. With no
        // rule, retain the application's existing visibility behavior.
        return permissions.findByOwnerIdAndViewerIdAndModule(owner.getId(),viewer.getId(),module.toUpperCase())
                .map(MemberDataVisibility::isCanView).orElse(legacyVisible);
    }
    @Transactional(readOnly=true) public boolean configured(Long owner, Long viewer, String module) { return permissions.findByOwnerIdAndViewerIdAndModule(owner,viewer,module).map(MemberDataVisibility::isCanView).orElse(false); }
    @Transactional(readOnly=true) public List<MemberDataVisibility> all() { return permissions.findAllByOrderByOwnerIdAscViewerIdAscModuleAsc(); }
    @Transactional(readOnly=true) public List<MemberDataVisibility> pair(Long owner, Long viewer) {
        return all().stream().filter(rule->rule.getOwner().getId().equals(owner)&&rule.getViewer().getId().equals(viewer)).toList();
    }
    @Transactional public void save(Long ownerId, Long viewerId, List<String> selected) {
        if(ownerId.equals(viewerId)) throw new IllegalArgumentException("An owner does not need a visibility rule for their own data.");
        UserAccount owner=users.findById(ownerId).orElseThrow(), viewer=users.findById(viewerId).orElseThrow();
        if(owner.getRole()==UserAccount.Role.MASTER_ADMIN || viewer.getRole()==UserAccount.Role.MASTER_ADMIN) throw new IllegalArgumentException("Master Admin data access is managed by the administrator role.");
        List<String> allowed=selected==null?List.of():selected.stream().map(String::toUpperCase).filter(MODULES::contains).distinct().toList();
        for(String module:MODULES){
            MemberDataVisibility entry=permissions.findByOwnerIdAndViewerIdAndModule(ownerId,viewerId,module).orElseGet(()->new MemberDataVisibility(owner,viewer,module,false));
            entry.setCanView(allowed.contains(module)); permissions.save(entry);
        }
    }
}
