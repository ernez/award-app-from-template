/**
 * Cross-cutting infrastructure: security, error handling and the interfaces and DTOs generated from
 * {@code contract/openapi.json} (sub-packages {@code api} and {@code api.model}). The module is open so that
 * every other module may use these types.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package pl.piomin.services.myaward.shared;

import org.springframework.modulith.ApplicationModule;
