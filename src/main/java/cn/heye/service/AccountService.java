package cn.heye.service;

import static cn.heye.exception.BusinessException.*;

import cn.heye.cache.ProductCatalogCache;
import cn.heye.exception.BusinessException;
import cn.heye.exception.BusinessException.Reason;
import cn.heye.model.Account;
import cn.heye.repository.AccountRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class AccountService {
    private final AccountRepository accounts;
    private final BCryptPasswordEncoder encoder;
    private final ApplicationEventPublisher events;

    public AccountService(
            AccountRepository accounts,
            BCryptPasswordEncoder encoder,
            ApplicationEventPublisher events) {
        this.accounts = accounts;
        this.encoder = encoder;
        this.events = events;
    }

    public Account currentUser(String username) {
        return accounts.findByUsername(username).orElseThrow(BusinessException::forbidden);
    }

    public Account get(long id) {
        return accounts.findById(id).orElseThrow(BusinessException::missing);
    }

    public Account activeFarmer(long id) {
        return accounts.findById(id)
                .filter(a -> a.isEnabled() && a.isFarmer())
                .orElseThrow(BusinessException::missing);
    }

    public List<Account> activeFarmers() {
        return accounts.findByRoleAndEnabledTrueOrderById("FARMER");
    }

    private static final List<String> DEMO_USERS =
            List.of("buyer", "farmer", "field", "grain", "garden", "admin");

    public List<Account> demoAccounts() {
        var ids = java.util.stream.LongStream.rangeClosed(1, DEMO_USERS.size()).boxed().toList();
        return accounts.findAllById(ids).stream()
                .filter(Account::isEnabled)
                .filter(a -> a.getUsername().equals(DEMO_USERS.get(a.getId().intValue() - 1)))
                .sorted(Comparator.comparing(Account::getId))
                .toList();
    }

    public List<Account> search(boolean farmers, String query) {
        String term = query.strip().toLowerCase(Locale.ROOT);
        return accounts.findByRoleOrderById(farmers ? "FARMER" : "BUYER").stream()
                .filter(
                        a ->
                                (a.getUsername() + " " + a.getNickname())
                                        .toLowerCase(Locale.ROOT)
                                        .contains(term))
                .toList();
    }

    public void register(String username, String nickname, String password) {
        require(
                username.matches("[A-Za-z0-9_]{4,20}"),
                Reason.REGISTRATION,
                "账号须为 4 至 20 位字母、数字或下划线。");
        require(
                !nickname.isBlank() && nickname.length() <= 20,
                Reason.REGISTRATION,
                "请填写 1 至 20 个字的昵称。");
        validatePassword(password, Reason.REGISTRATION);
        Account buyer =
                new Account(username, encoder.encode(password), "BUYER", nickname.strip(), "");
        try {
            accounts.save(buyer);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(Reason.REGISTRATION, "该账号已被使用，请换一个账号。");
        }
    }

    @Transactional
    public void createFarmer(String username, String password, String nickname, String intro) {
        require(
                username.matches("[A-Za-z0-9_]{4,20}")
                        && accounts.findByUsername(username).isEmpty(),
                Reason.FARM_PROFILE,
                "账号已存在或格式错误，请使用 4 至 20 位字母、数字或下划线。");
        validatePassword(password, Reason.FARM_PROFILE);
        validateProfile(nickname, intro);
        accounts.save(
                new Account(
                        username,
                        encoder.encode(password),
                        "FARMER",
                        nickname.strip(),
                        intro.strip()));
    }

    @Transactional
    public Account setEnabled(long id, boolean enabled) {
        Account target = get(id);
        if (target.isAdmin()) throw forbidden();
        target.setEnabled(enabled);
        if (target.isFarmer()) events.publishEvent(new ProductCatalogCache.Changed());
        return target;
    }

    @Transactional
    public void updateFarmer(long id, String nickname, String intro) {
        Account farm = get(id);
        if (!farm.isFarmer()) throw forbidden();
        validateProfile(nickname, intro);
        farm.updateProfile(nickname.strip(), intro.strip());
        events.publishEvent(new ProductCatalogCache.Changed());
    }

    private static void validateProfile(String name, String intro) {
        require(
                !name.isBlank() && name.length() <= 24 && !intro.isBlank() && intro.length() <= 500,
                Reason.FARM_PROFILE,
                "请填写农户名称（最多 24 字）与介绍（最多 500 字）。");
    }

    private static void validatePassword(String password, Reason reason) {
        require(
                !password.isBlank()
                        && password.length() >= 8
                        && password.getBytes(StandardCharsets.UTF_8).length <= 72,
                reason,
                "密码至少 8 个字符，且不超过 72 字节。");
    }
}
