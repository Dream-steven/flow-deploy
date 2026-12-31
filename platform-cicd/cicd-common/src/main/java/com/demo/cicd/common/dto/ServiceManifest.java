package com.demo.cicd.common.dto;

import java.util.List;

/**
 * 清单拉取响应：本 workerTag 下的服务清单与版本号。
 */
public class ServiceManifest {

    private long version;
    private List<ServiceManifestItem> services;

    public ServiceManifest() {
    }

    public ServiceManifest(long version, List<ServiceManifestItem> services) {
        this.version = version;
        this.services = services;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }

    public List<ServiceManifestItem> getServices() {
        return services;
    }

    public void setServices(List<ServiceManifestItem> services) {
        this.services = services;
    }
}
