package com.tandem.config;

import com.tandem.web.FeatureAccessInterceptor;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.FeatureAccessService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class FeatureAccessWebConfig implements WebMvcConfigurer {
    private final ObjectProvider<FeatureAccessService> access;
    private final ObjectProvider<UserAccountRepository> users;

    public FeatureAccessWebConfig(ObjectProvider<FeatureAccessService> access,
                                  ObjectProvider<UserAccountRepository> users) {
        this.access = access;
        this.users = users;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        FeatureAccessService featureAccess = access.getIfAvailable();
        UserAccountRepository accounts = users.getIfAvailable();
        if (featureAccess != null && accounts != null) {
            registry.addInterceptor(new FeatureAccessInterceptor(featureAccess, accounts));
        }
    }
}
