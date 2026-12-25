package com.tandem.service;
import com.tandem.model.*;import com.tandem.repository.*;import org.springframework.security.access.AccessDeniedException;import org.springframework.security.core.session.SessionInformation;import org.springframework.security.core.session.SessionRegistry;import org.springframework.security.core.userdetails.UserDetails;import org.springframework.security.crypto.password.PasswordEncoder;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;import org.springframework.transaction.support.TransactionSynchronization;import org.springframework.transaction.support.TransactionSynchronizationManager;
@Service public class AccountService{
 private final UserAccountRepository users;private final PasswordEncoder encoder;private final AuditLogRepository audit;private final RememberMeTokenService rememberMeTokens;private final SessionRegistry sessionRegistry;private final org.springframework.beans.factory.ObjectProvider<com.tandem.api.MobileTokenService> mobileTokens;
 public AccountService(UserAccountRepository u,PasswordEncoder e,AuditLogRepository a,RememberMeTokenService rememberMeTokens,SessionRegistry sessionRegistry){this(u,e,a,rememberMeTokens,sessionRegistry,null);}
 @org.springframework.beans.factory.annotation.Autowired public AccountService(UserAccountRepository u,PasswordEncoder e,AuditLogRepository a,RememberMeTokenService rememberMeTokens,SessionRegistry sessionRegistry,org.springframework.beans.factory.ObjectProvider<com.tandem.api.MobileTokenService> mobileTokens){users=u;encoder=e;audit=a;this.rememberMeTokens=rememberMeTokens;this.sessionRegistry=sessionRegistry;this.mobileTokens=mobileTokens;}
 @Transactional public void updateDisplayName(UserAccount user,String name){user.setDisplayName(name.trim());users.save(user);}
 @Transactional public void changePassword(UserAccount user,String current,String next,String currentSessionId){com.tandem.security.PasswordPolicy.requireValid(next);if(!encoder.matches(current,user.getPasswordHash()))throw new IllegalArgumentException("Current password was not accepted.");user.setPasswordHash(encoder.encode(next));user.setMustChangePassword(false);users.save(user);rememberMeTokens.revokeAll(user.getEmail());if(mobileTokens!=null)mobileTokens.ifAvailable(service->service.revokeAllFor(user));Runnable expireOtherSessions=()->sessionRegistry.getAllPrincipals().stream().filter(principal->username(principal).equalsIgnoreCase(user.getEmail())).flatMap(principal->sessionRegistry.getAllSessions(principal,false).stream()).filter(session->!session.getSessionId().equals(currentSessionId)).forEach(SessionInformation::expireNow);if(TransactionSynchronizationManager.isSynchronizationActive())TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCommit(){expireOtherSessions.run();}});else expireOtherSessions.run();}
 /**
  * Password change for stateless clients. Mobile sessions are not backed by an HTTP session,
  * so there is no current session id to preserve; the same password policy still applies.
  */
 @Transactional public void changePassword(UserAccount user,String current,String next){changePassword(user,current,next,null);}
 private String username(Object principal){return principal instanceof UserDetails details?details.getUsername():principal instanceof String value?value:"";}
 @Transactional public void setActive(Long id,boolean active,UserAccount admin){if(admin.getRole()!=UserAccount.Role.MASTER_ADMIN)throw new AccessDeniedException("Master Admin role required.");UserAccount affected=users.findById(id).orElseThrow();if(affected.getId().equals(admin.getId())&&!active)throw new IllegalArgumentException("You cannot deactivate your own account.");if(affected.getRole()==UserAccount.Role.MASTER_ADMIN&&affected.isActive()&&!active&&users.countByRoleAndActiveTrue(UserAccount.Role.MASTER_ADMIN)<=1)throw new IllegalArgumentException("At least one active Master Admin must remain.");boolean before=affected.isActive();affected.setActive(active);if(before&&!active)rememberMeTokens.revokeAll(affected.getEmail());audit.save(new AuditLog(admin,affected,"USER",id,active?"ACTIVATE":"DEACTIVATE",String.valueOf(before),String.valueOf(active),"Admin changed account access status"));}

 /** Admin-issued temporary password. Returns the plaintext once for the admin to hand over; only the hash is stored. */
 @Transactional public String adminResetPassword(Long id,String requestedTemporary,UserAccount admin){
  if(admin.getRole()!=UserAccount.Role.MASTER_ADMIN)throw new AccessDeniedException("Master Admin role required.");
  UserAccount affected=users.findById(id).orElseThrow(()->new IllegalArgumentException("That account could not be found."));
  if(affected.getRole()==UserAccount.Role.MASTER_ADMIN)throw new IllegalArgumentException("Master Admin password cannot be reset here.");
  String temporary=requestedTemporary==null||requestedTemporary.isBlank()?generateTemporaryPassword():requestedTemporary;
  com.tandem.security.PasswordPolicy.requireValid(temporary);
  affected.setPasswordHash(encoder.encode(temporary));
  affected.setMustChangePassword(true);
  users.save(affected);
  rememberMeTokens.revokeAll(affected.getEmail());
  if(mobileTokens!=null)mobileTokens.ifAvailable(service->service.revokeAllFor(affected));
  sessionRegistry.getAllPrincipals().stream().filter(principal->username(principal).equalsIgnoreCase(affected.getEmail())).flatMap(principal->sessionRegistry.getAllSessions(principal,false).stream()).forEach(SessionInformation::expireNow);
  audit.save(new AuditLog(admin,affected,"USER",id,"PASSWORD_RESET",null,"temporary password issued; change required on next sign-in","Admin reset member password"));
  return temporary;
 }
 private static String generateTemporaryPassword(){
  String alphabet="ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
  java.security.SecureRandom random=new java.security.SecureRandom();
  StringBuilder value=new StringBuilder("Tandem-");
  for(int i=0;i<12;i++)value.append(alphabet.charAt(random.nextInt(alphabet.length())));
  return value.toString();
 }
}
