package dev.teamboard.support;

import dev.teamboard.auth.TokenService;
import dev.teamboard.org.Membership;
import dev.teamboard.org.MembershipRepository;
import dev.teamboard.org.Organization;
import dev.teamboard.org.OrganizationRepository;
import dev.teamboard.org.Role;
import dev.teamboard.user.User;
import dev.teamboard.user.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class TestData {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final MembershipRepository membershipRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final JdbcTemplate jdbcTemplate;

    public TestData(
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            MembershipRepository membershipRepository,
            PasswordEncoder passwordEncoder,
            TokenService tokenService,
            JdbcTemplate jdbcTemplate) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.jdbcTemplate = jdbcTemplate;
    }

    public User createUser(String email, String displayName) {
        String normalized = User.normalizeEmail(email);
        return userRepository.saveAndFlush(
                new User(normalized, passwordEncoder.encode("TestPassword123!"), displayName));
    }

    public String tokenFor(User user) {
        return tokenService.issueToken(user.getId());
    }

    public Organization createOrg(String name, User owner) {
        Organization org = organizationRepository.saveAndFlush(new Organization(name, owner.getId()));
        membershipRepository.saveAndFlush(new Membership(org, owner, Role.OWNER));
        return org;
    }

    public Membership addMember(Organization org, User user, Role role) {
        return membershipRepository.saveAndFlush(new Membership(org, user, role));
    }

    public void cleanupByEmailSuffix(String suffix) {
        jdbcTemplate.update(
                "DELETE FROM organizations WHERE created_by IN (SELECT id FROM users WHERE email LIKE ?)",
                "%" + suffix);
        jdbcTemplate.update("DELETE FROM users WHERE email LIKE ?", "%" + suffix);
    }
}
