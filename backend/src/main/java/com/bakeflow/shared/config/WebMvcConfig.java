package com.bakeflow.shared.config;

import com.bakeflow.shared.security.AccessRuleInterceptor;
import com.bakeflow.shared.security.BranchScopeGuard;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Registers the access-rule interceptor for every handler (TD-21). */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final ObjectProvider<BranchScopeGuard> branchScopeGuard;

    public WebMvcConfig(ObjectProvider<BranchScopeGuard> branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AccessRuleInterceptor(branchScopeGuard));
    }
}
