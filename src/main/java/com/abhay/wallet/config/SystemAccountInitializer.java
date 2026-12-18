package com.abhay.wallet.config;

import com.abhay.wallet.domain.Account;
import com.abhay.wallet.repository.AccountRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class SystemAccountInitializer implements ApplicationRunner {

    private final AccountRepository accountRepository;

    public SystemAccountInitializer(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (accountRepository.findByOwnerName(Account.SYSTEM_OWNER).isEmpty()) {
            accountRepository.save(new Account(Account.SYSTEM_OWNER));
        }
    }
}
