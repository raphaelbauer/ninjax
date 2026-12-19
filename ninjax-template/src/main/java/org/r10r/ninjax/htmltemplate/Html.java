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
package org.r10r.ninjax.htmltemplate;


/**
 * This allows to render the rawHtml string as is into the template.
 * Only render values you fully control, otherwise you will get security 
 * incidents and your app is open to XSS attacks.
 * 
 * The good new is that anything else will be escaped by default.
 */
public record Html(String rawHtml) {
    
}
