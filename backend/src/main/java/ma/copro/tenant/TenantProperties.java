package ma.copro.tenant;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param baseDomain domaine principal : un sous-domaine de ce domaine designe un immeuble (ex. almanar.coproprietaires.ma)
 */
@ConfigurationProperties(prefix = "app.tenant")
public record TenantProperties(String baseDomain) {
}
