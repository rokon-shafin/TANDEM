package com.tandem.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity @Table(name="users")
public class UserAccount {
    public enum Role { MASTER_ADMIN, USER }
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false, unique=true, length=254) private String email;
    @Column(name="display_name", nullable=false, length=100) private String displayName;
    @Column(name="password_hash", nullable=false) private String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=20) private Role role=Role.USER;
    @Column(nullable=false) private boolean active=true;
    @Column(name="task_reminder_minutes", nullable=false) private int taskReminderMinutes=0;
    @Column(name="appearance_theme",nullable=false,length=20) private String appearanceTheme="LIGHT";
    @Column(name="accent_palette",nullable=false,length=20) private String accentPalette="OCEAN";
    @Column(name="background_style",nullable=false,length=20) private String backgroundStyle="CLOUD";
    @Column(name="compact_density",nullable=false) private boolean compactDensity=false;
    @Column(name="reduce_motion",nullable=false) private boolean reduceMotion=false;
    @Column(nullable=false,length=64) private String timezone="Asia/Dhaka";
    @Column(name="feature_access",nullable=false,columnDefinition="TEXT") private String featureAccess="ALL";
    @Column(name="created_at", nullable=false) private Instant createdAt=Instant.now();
    public Long getId(){return id;} public String getEmail(){return email;} public void setEmail(String v){email=v;}
    public String getDisplayName(){return displayName;} public void setDisplayName(String v){displayName=v;}
    public String getFeatureAccess(){return featureAccess;} public void setFeatureAccess(String v){featureAccess=v==null?"":v;}
    public boolean hasFeature(String name){return role==Role.MASTER_ADMIN||"ALL".equalsIgnoreCase(featureAccess==null?"":featureAccess.trim())||java.util.Arrays.stream(featureAccess==null?new String[0]:featureAccess.split(",")).map(String::trim).anyMatch(value->value.equalsIgnoreCase(name));}
    public String getPasswordHash(){return passwordHash;} public void setPasswordHash(String v){passwordHash=v;}
    public Role getRole(){return role;} public void setRole(Role v){role=v;}
    public boolean isActive(){return active;} public void setActive(boolean v){active=v;}
    public Instant getCreatedAt(){return createdAt;}
    public int getTaskReminderMinutes(){return taskReminderMinutes;}
    public void setTaskReminderMinutes(int value){if(value!=0&&value!=30&&value!=60&&value!=120&&value!=240&&value!=480)throw new IllegalArgumentException("Choose a supported reminder interval.");taskReminderMinutes=value;}
    public String getAppearanceTheme(){return appearanceTheme;} public String getAccentPalette(){return accentPalette;} public String getBackgroundStyle(){return backgroundStyle;} public boolean isCompactDensity(){return compactDensity;} public boolean isReduceMotion(){return reduceMotion;} public String getTimezone(){return timezone;}
    public void setAppearance(String theme,String accent,String background,boolean compact,boolean motion){if(!java.util.Set.of("LIGHT","DARK","GRADIENT","SYSTEM").contains(theme)||!java.util.Set.of("OCEAN","LAVENDER","FOREST","SUNSET").contains(accent)||!java.util.Set.of("CLOUD","DUSK","PAPER").contains(background))throw new IllegalArgumentException("Choose a supported appearance option.");this.appearanceTheme=theme;this.accentPalette=accent;this.backgroundStyle=background;this.compactDensity=compact;this.reduceMotion=motion;}
    public void setTimezone(String timezone){if(timezone==null||timezone.length()>64)throw new IllegalArgumentException("Invalid timezone.");java.time.ZoneId.of(timezone);this.timezone=timezone;}
}
