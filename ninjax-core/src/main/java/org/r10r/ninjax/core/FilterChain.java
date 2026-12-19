/*
 * Copyright (C) the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.r10r.ninjax.core;

import java.util.List;

public class FilterChain {
    private final List<NinjaFilter> filters;
    private final int index;
    private final Router.ControllerMethod controller;

    public FilterChain(List<NinjaFilter> filters, int index, Router.ControllerMethod controller) {
        this.filters = filters;
        this.index = index;
        this.controller = controller;
    }

    public Result doFilter(Request request) {
        if (index < filters.size()) {
            return filters.get(index).doFilter(request, new FilterChain(filters, index + 1, controller));
        } else {
            return controller.executeMethod(request);
        }
    }
}
