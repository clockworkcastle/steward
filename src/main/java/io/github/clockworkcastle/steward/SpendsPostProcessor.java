package io.github.clockworkcastle.steward;

import java.lang.reflect.Method;

import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.framework.autoproxy.AbstractBeanFactoryAwareAdvisingPostProcessor;
import org.springframework.aop.support.AopUtils;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;

/**
 * Makes &#64;Spends work: beans with such methods get a proxy that checks each call before it runs and counts it after
 * (Spring's own AOP, as for &#64;Async and &#64;Validated: no AspectJ needed). StewardAutoConfiguration adds it.
 */
public class SpendsPostProcessor extends AbstractBeanFactoryAwareAdvisingPostProcessor {

    /** The Steward is looked up on the first call, so the proxies can be made before it exists. */
    public SpendsPostProcessor(ObjectProvider<Steward> steward) {
        MethodInterceptor guard = call -> {
            Method method = call.getThis() == null ? call.getMethod()
                    : AopUtils.getMostSpecificMethod(call.getMethod(), call.getThis().getClass());
            Spends spends = AnnotatedElementUtils.findMergedAnnotation(method, Spends.class);
            if (spends == null) {
                spends = AnnotatedElementUtils.findMergedAnnotation(call.getMethod(), Spends.class);
            }
            Steward s = steward.getObject();
            s.check(spends.resource(), spends.cost(), spends.priority().length > 0 ? spends.priority()[0] : Steward.priority());
            s.pace(spends.resource());
            Object answer = call.proceed();
            s.spent(spends.resource(), spends.cost());
            return answer;
        };
        this.advisor = new DefaultPointcutAdvisor(AnnotationMatchingPointcut.forMethodAnnotation(Spends.class), guard);
    }
}
