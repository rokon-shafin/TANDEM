package com.tandem.service;
import com.tandem.model.*;import com.tandem.repository.*;import org.springframework.security.crypto.password.PasswordEncoder;import org.springframework.dao.DataIntegrityViolationException;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;
@Service public class RegistrationService{
 private final UserAccountRepository users;private final InvitationRepository invitations;private final PasswordEncoder encoder;
 public RegistrationService(UserAccountRepository users,InvitationRepository invitations,PasswordEncoder encoder){this.users=users;this.invitations=invitations;this.encoder=encoder;}
 @Transactional public String register(String email,String displayName,String rawPassword,String invitationCode){
  String normalized=email.trim().toLowerCase(java.util.Locale.ROOT);
  Invitation invitation=invitations.findByCodeForUpdate(invitationCode.trim()).filter(Invitation::isUsable).orElse(null);
  if(invitation==null||users.existsByEmailIgnoreCase(normalized))return "Registration could not be completed. Check the invitation details and try again.";
  if(rawPassword==null||rawPassword.length()<12||rawPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)return "Password must be 12 to 72 UTF-8 bytes.";
  UserAccount user=new UserAccount();user.setEmail(normalized);user.setDisplayName(displayName.trim());user.setPasswordHash(encoder.encode(rawPassword));user.setRole(UserAccount.Role.USER);user.setFeatureAccess(invitation.getAllowedFeatures());
  try { users.saveAndFlush(user); } catch(DataIntegrityViolationException race) { return "Registration could not be completed. Check the invitation details and try again."; }
  invitation.setUsedCount(invitation.getUsedCount()+1);return null;
 }
}
