package com.tandem.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalTime;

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
    @Column(name="quiet_hours_start") private LocalTime quietHoursStart;
    @Column(name="quiet_hours_end") private LocalTime quietHoursEnd;
    @Column(name="accountability_early_reminder_minutes",nullable=false) private int accountabilityEarlyReminderMinutes=15;
    @Column(nullable=false,length=64) private String timezone="Asia/Dhaka";
    @Column(name="feature_access",nullable=false,columnDefinition="TEXT") private String featureAccess="ALL";
    @Column(name="must_change_password", nullable=false) private boolean mustChangePassword=false;
    @Column(name="created_at", nullable=false) private Instant createdAt=Instant.now();
    public Long getId(){return id;} public String getEmail(){return email;} public void setEmail(String v){email=v;}
    public String getDisplayName(){return displayName;} public void setDisplayName(String v){displayName=v;}
    public String getFeatureAccess(){return featureAccess;} public void setFeatureAccess(String v){featureAccess=v==null?"":v;}
    public boolean hasFeature(String name){return role==Role.MASTER_ADMIN||"ALL".equalsIgnoreCase(featureAccess==null?"":featureAccess.trim())||java.util.Arrays.stream(featureAccess==null?new String[0]:featureAccess.split(",")).map(String::trim).anyMatch(value->value.equalsIgnoreCase(name));}
    public String getPasswordHash(){return passwordHash;} public void setPasswordHash(String v){passwordHash=v;}
    public Role getRole(){return role;} public void setRole(Role v){role=v;}
    public boolean isActive(){return active;} public void setActive(boolean v){active=v;}
    public boolean isMustChangePassword(){return mustChangePassword;} public void setMustChangePassword(boolean v){mustChangePassword=v;}
    public Instant getCreatedAt(){return createdAt;}
    public int getTaskReminderMinutes(){return taskReminderMinutes;}
    public void setTaskReminderMinutes(int value){if(value!=0&&value!=30&&value!=60&&value!=120&&value!=240&&value!=480)throw new IllegalArgumentException("Choose a supported reminder interval.");taskReminderMinutes=value;}
    public String getAppearanceTheme(){return appearanceTheme;} public String getAccentPalette(){return accentPalette;} public String getBackgroundStyle(){return backgroundStyle;} public boolean isCompactDensity(){return compactDensity;} public boolean isReduceMotion(){return reduceMotion;} public String getTimezone(){return timezone;}
    public void setAppearance(String theme,String accent,String background,boolean compact,boolean motion){String mode=normalise(theme),palette=normaliseAccent(accent),backdrop=normalise(background);if(!java.util.Set.of("LIGHT","DARK","GRADIENT","SYSTEM").contains(mode)||!ACCENT_PALETTES.contains(palette)||!java.util.Set.of("CLOUD","DUSK","PAPER").contains(backdrop))throw new IllegalArgumentException("Choose a supported appearance option.");this.appearanceTheme=mode;this.accentPalette=palette;this.backgroundStyle=backdrop;this.compactDensity=compact;this.reduceMotion=motion;}
    private static final java.util.Set<String> ACCENT_PALETTES = java.util.Set.of("OCEAN","LAVENDER","FOREST","SUNSET");
    private static String normalise(String value){return value==null?null:value.trim().toUpperCase(java.util.Locale.ROOT);}
    /** Android sends the older accent names; map them onto the palette the web UI renders. */
    private static String normaliseAccent(String accent){String value=normalise(accent);if(value==null)return null;return switch(value){case "SAGE"->"FOREST";case "VIOLET"->"LAVENDER";case "GRAPHITE"->"SUNSET";default->value;};}
    public LocalTime getQuietHoursStart(){return quietHoursStart;} public LocalTime getQuietHoursEnd(){return quietHoursEnd;}
    public void setQuietHours(LocalTime start,LocalTime end){this.quietHoursStart=start;this.quietHoursEnd=end;}
    public int getAccountabilityEarlyReminderMinutes(){return accountabilityEarlyReminderMinutes;}
    public void setAccountabilityEarlyReminderMinutes(Integer value){int minutes=value==null?15:value;if(minutes!=0&&minutes!=5&&minutes!=10&&minutes!=15&&minutes!=30&&minutes!=60)throw new IllegalArgumentException("Choose a supported early reminder interval.");this.accountabilityEarlyReminderMinutes=minutes;}
    public void setTimezone(String timezone){if(timezone==null||timezone.length()>64)throw new IllegalArgumentException("Invalid timezone.");java.time.ZoneId.of(timezone);this.timezone=timezone;}
}
