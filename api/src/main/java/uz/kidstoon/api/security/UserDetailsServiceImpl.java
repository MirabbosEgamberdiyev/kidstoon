package uz.kidstoon.api.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.domain.entity.Membership;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.AppUserRepository;
import uz.kidstoon.domain.repository.MembershipRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserAccountRepository userAccountRepository;
    private final MembershipRepository membershipRepository;
    private final AppUserRepository appUserRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        // 1. Try loading from multi-tenant user_account
        var accountOpt = userAccountRepository.findByEmailIgnoreCase(email);
        if (accountOpt.isPresent()) {
            UserAccount account = accountOpt.get();
            List<Membership> memberships = membershipRepository.findByUserId(account.getId());
            Membership primary = memberships.stream().findFirst().orElse(null);
            return new UserPrincipal(
                    account,
                    primary != null ? primary.getTenant().getId() : null,
                    primary != null ? primary.getRole() : null
            );
        }

        // 2. Fallback to legacy app_user
        var legacyOpt = appUserRepository.findByEmail(email);
        if (legacyOpt.isPresent()) {
            return new UserPrincipal(legacyOpt.get());
        }

        throw new UsernameNotFoundException("User not found with email: " + email);
    }
}
