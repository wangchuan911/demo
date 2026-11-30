package com.hubidaauto.servmarket.module.order.model;

import com.hubidaauto.servmarket.module.order.service.BaseOrderService$$ReturnTypeWrapper;
import org.welisdoon.web.vertx.annotation.VertxServiceProxy;

/**
 * @Classname IServMallOrderService
 * @Description TODO
 * @Author wang.zhidong
 * @Date 2021/8/16 17:04
 */
@VertxServiceProxy(targetClass = "com.hubidaauto.servmarket.module.order.service.BaseOrderService", address = "{wechat-app-hubida.appID}")
public interface IBaseOrderService extends BaseOrderService$$ReturnTypeWrapper {

}
