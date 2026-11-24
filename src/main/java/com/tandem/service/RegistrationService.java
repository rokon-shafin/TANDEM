package com.tandem.service;
import com.tandem.model.*;import com.tandem.repository.*;import org.springframework.security.crypto.password.PasswordEncoder;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;
@Service public class RegistrationService{
 private final UserAccountRepository users;private final InvitationRepository invitations;private final PasswordEncoder encoder;
 public RegistrationService(UserAccountRepository users,InvitationRepository invitations,PasswordEncoder encoder){this.users=users;this.invitations=invitations;this.encoder=encoder;}
 @Transactional public String register(String email,String displayName,String rawPassword,String invitationCode){
  String normalized=email.trim().toLowerCase(java.util.Locale.ROOT);
  if(users.existsByEmailIgnoreCase(normalized))return "An account with that email already exists.";
  Invitation invitation=invitations.findByCodeForUpdate(invitationCode.trim()).filter(Invitation::isUsable).orElse(null);
  if(invitation==null)return "Invitation code is invalid or expired.";
  UserAccount user=new UserAccount();user.setEmail(normalized);user.setDisplayName(displayName.trim());user.setPasswordHash(encoder.encode(rawPassword));user.setRole(UserAccount.Role.USER);user.setFeatureAccess(invitation.getAllowedFeatures());
  users.saveAndFlush(user);
  invitation.setUsedCount(invitation.getUsedCount()+1);return null;
 }
}
